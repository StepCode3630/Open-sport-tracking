package org.ssmap

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal data class LiveRecording(
    val workoutId: Long,
    val activeMillisBeforeSegment: Long,
    val segmentStartedAt: Long,
    val lastFixAt: Long? = null,
    val speedMetersPerSecond: Double? = null,
    val autoPaused: Boolean = false,
) {
    fun gpsLost(freshFix: Boolean) = !autoPaused && lastFixAt != null && !freshFix
}

class RecordingService : Service(), LocationListener {
    private val app get() = application as TrackingApp
    private val dao get() = app.database.workouts()
    private val locationManager get() = getSystemService(LocationManager::class.java)
    private val notificationManager get() = getSystemService(NotificationManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    private var activeWorkout: Workout? = null
    private var segment: RecordingSegment? = null
    private var autoPause: AutoPause? = null
    private var checkpointJob: Job? = null

    private var notificationLabel: Int? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            appLanguage.collect {
                notificationManager.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, localized().getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW,
                ))
                notificationLabel?.let { notificationManager.notify(NOTIFICATION_ID, notification(it)) }
            }
        }
        scope.launch {
            for (command in commands) {
                try {
                    command()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: RuntimeException) {
                    Log.e(TAG, "Recording stopped after an error", error)
                    app.recordingError.value = if (error is SecurityException) {
                        R.string.location_required
                    } else {
                        R.string.recording_error
                    }
                    stopSelf()
                    break
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val requestedAt = SystemClock.elapsedRealtime()
        when (intent?.action) {
            START, RESUME -> {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    app.recordingError.value = R.string.location_required
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
                if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    app.recordingError.value = R.string.location_disabled
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
                try {
                    startForeground(NOTIFICATION_ID, notification(R.string.recording),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                } catch (error: SecurityException) {
                    app.recordingError.value = R.string.location_required
                    stopSelfResult(startId)
                    return START_NOT_STICKY
                }
                commands.trySend {
                    startOrResume(intent, startId)
                }
            }

            PAUSE -> commands.trySend { pause(requestedAt, startId) }
            FINISH -> commands.trySend { finish(requestedAt, startId) }
            else -> stopSelfResult(startId)
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private suspend fun startOrResume(intent: Intent, startId: Int) {
        if (segment != null) return
        val existing = dao.openWorkout()
        val workout = when {
            intent.action == START && existing == null -> {
                val sport = Sport.entries.firstOrNull { it.name == intent.getStringExtra(SPORT) }
                if (sport == null) {
                    stopSelfResult(startId)
                    return
                }
                val newWorkout = Workout(sport = sport, startedAt = System.currentTimeMillis())
                newWorkout.copy(id = dao.insert(newWorkout))
            }
            intent.action == RESUME && existing != null -> {
                existing.copy(status = WorkoutStatus.RECORDING, segment = existing.segment + 1).also {
                    dao.update(it)
                }
            }
            else -> {
                stopSelfResult(startId)
                return
            }
        }

        val startedAt = SystemClock.elapsedRealtime()
        activeWorkout = workout
        val options = getSharedPreferences(RECORDING_OPTIONS, MODE_PRIVATE)
        autoPause = if (autoPauseEnabled(workout.sport, options::getBoolean))
            AutoPause(startedAt) else null
        segment = RecordingSegment(startedAt, workout.activeMillis, workout.distanceMeters)
        app.liveRecording.value = LiveRecording(workout.id, workout.activeMillis, startedAt)
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, this, mainLooper)
        options.edit { putString(LAST_RECORDING_SPORT, workout.sport.name) }
        checkpointJob?.cancel()
        checkpointJob = scope.launch {
            while (isActive) {
                delay(5_000L)
                commands.send { checkpoint() }
            }
        }
    }

    override fun onLocationChanged(location: Location) {
        val fix = GpsFix(
            latitude = location.latitude,
            longitude = location.longitude,
            elapsedMillis = location.elapsedRealtimeNanos / 1_000_000,
            recordedAt = location.time,
            altitudeMeters = location.altitude.takeIf { location.hasAltitude() && it.isFinite() },
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.NaN,
            speedMetersPerSecond = location.speed.toDouble().takeIf { location.hasSpeed() },
        )
        commands.trySend { saveFix(fix) }
    }

    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) = Unit

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private suspend fun saveFix(fix: GpsFix) {
        var workout = activeWorkout ?: return
        if (autoPause?.update(fix) == true) {
            val current = segment ?: return
            val paused = workout.copy(status = WorkoutStatus.PAUSED,
                activeMillis = maxOf(workout.activeMillis, current.activeMillis(fix.elapsedMillis)))
            dao.update(paused)
            activeWorkout = paused
            segment = null
            app.liveRecording.value = LiveRecording(paused.id, paused.activeMillis, fix.elapsedMillis, autoPaused = true)
            notificationManager.notify(NOTIFICATION_ID, notification(R.string.auto_paused))
            return
        }
        val resuming = segment == null
        if (resuming) {
            workout = workout.copy(status = WorkoutStatus.RECORDING, segment = workout.segment + 1)
            segment = RecordingSegment(fix.elapsedMillis, workout.activeMillis, workout.distanceMeters)
        }
        val point = segment?.accept(fix) ?: return
        val updated = workout.copy(
            activeMillis = maxOf(workout.activeMillis, point.activeMillis),
            distanceMeters = point.distanceMeters,
        )
        app.database.withTransaction {
            dao.insert(TrackPoint(
                workoutId = workout.id,
                segment = workout.segment,
                recordedAt = fix.recordedAt,
                activeMillis = point.activeMillis,
                latitude = fix.latitude,
                longitude = fix.longitude,
                altitudeMeters = fix.altitudeMeters,
                accuracyMeters = fix.accuracyMeters,
                speedMetersPerSecond = point.speedMetersPerSecond,
            ))
            dao.update(updated)
        }
        activeWorkout = updated
        if (resuming) {
            app.liveRecording.value = LiveRecording(workout.id, workout.activeMillis, fix.elapsedMillis)
            notificationManager.notify(NOTIFICATION_ID, notification(R.string.recording))
        }
        app.liveRecording.value = app.liveRecording.value?.copy(
            lastFixAt = fix.elapsedMillis,
            speedMetersPerSecond = point.speedMetersPerSecond,
        )
    }

    private suspend fun checkpoint() {
        val workout = activeWorkout ?: return
        val duration = segment?.activeMillis(SystemClock.elapsedRealtime()) ?: return
        val updated = workout.copy(activeMillis = maxOf(workout.activeMillis, duration))
        dao.update(updated)
        activeWorkout = updated
    }

    private suspend fun pause(requestedAt: Long, startId: Int) {
        val workout = activeWorkout
        if (workout == null) {
            if (dao.openWorkout()?.status != WorkoutStatus.PAUSED) stopSelfResult(startId)
            return
        }
        val duration = segment?.activeMillis(requestedAt) ?: workout.activeMillis
        dao.update(workout.copy(status = WorkoutStatus.PAUSED, activeMillis = maxOf(workout.activeMillis, duration)))
        stopSampling()
        notificationManager.notify(NOTIFICATION_ID, notification(R.string.paused))
    }

    private suspend fun finish(requestedAt: Long, startId: Int) {
        val workout = activeWorkout ?: dao.openWorkout()
        if (workout != null) {
            val duration = segment?.activeMillis(requestedAt) ?: workout.activeMillis
            app.monthlyGoals.finish(workout.copy(
                status = WorkoutStatus.FINISHED,
                activeMillis = maxOf(workout.activeMillis, duration),
                finishedAt = System.currentTimeMillis(),
            ))
        }
        stopSampling()
        stopSelfResult(startId)
    }

    private fun stopSampling() {
        checkpointJob?.cancel()
        checkpointJob = null
        locationManager.removeUpdates(this)
        activeWorkout = null
        autoPause = null
        segment = null
        app.liveRecording.value = null
    }

    private fun notification(stateLabel: Int): Notification {
        notificationLabel = stateLabel
        val openApp = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(this, 0, openApp, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_track)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(localized().getString(stateLabel))
            .setContentIntent(pending)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopSampling()
        commands.close()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        internal const val RECORDING_OPTIONS = "recording-options"
        const val START = "org.ssmap.recording.START"
        const val RESUME = "org.ssmap.recording.RESUME"
        const val PAUSE = "org.ssmap.recording.PAUSE"
        const val FINISH = "org.ssmap.recording.FINISH"
        const val SPORT = "sport"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "RecordingService"
    }
}
