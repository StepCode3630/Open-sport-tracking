package org.ssmap

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.ceil
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal sealed interface RecordingGps {
    data object Searching : RecordingGps
    data object PermissionNeeded : RecordingGps
    data object Disabled : RecordingGps
    data class Ready(val accuracyMeters: Int, val latitude: Double, val longitude: Double) : RecordingGps
}

@SuppressLint("MissingPermission")
@Composable
internal fun rememberRecordingGps(): State<RecordingGps?> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState<RecordingGps?>(null, context, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                value = RecordingGps.PermissionNeeded
                return@repeatOnLifecycle
            }
            val locations = context.getSystemService(LocationManager::class.java)
            val provider = LocationManager.GPS_PROVIDER
            var sampling = false
            var expiry: Job? = null
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (!sampling || !location.hasAccuracy() ||
                        location.accuracy !in 0f..MAX_RECORDING_ACCURACY_METERS) return
                    val remaining = recordingFixValidityMillis(
                        location.elapsedRealtimeNanos / 1_000_000, SystemClock.elapsedRealtime(),
                    )
                    if (remaining == 0L) return
                    value = RecordingGps.Ready(ceil(location.accuracy).toInt(), location.latitude, location.longitude)
                    expiry?.cancel()
                    expiry = launch {
                        delay(remaining)
                        value = RecordingGps.Searching
                    }
                }

                override fun onProviderDisabled(provider: String) = Unit
                override fun onProviderEnabled(provider: String) = Unit

                @Suppress("OVERRIDE_DEPRECATION")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }

            fun refreshProvider() {
                if (!locations.isProviderEnabled(provider)) {
                    if (sampling) locations.removeUpdates(listener)
                    sampling = false
                    expiry?.cancel()
                    value = RecordingGps.Disabled
                } else if (!sampling) {
                    try {
                        locations.requestLocationUpdates(provider, 1_000L, 0f, listener, Looper.getMainLooper())
                        sampling = true
                        value = RecordingGps.Searching
                    } catch (_: SecurityException) {
                        value = RecordingGps.PermissionNeeded
                    }
                }
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = refreshProvider()
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED)
            try {
                refreshProvider()
                awaitCancellation()
            } finally {
                context.unregisterReceiver(receiver)
                if (sampling) locations.removeUpdates(listener)
            }
        }
    }
}
