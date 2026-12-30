package org.ssmap

import android.app.Application
import androidx.annotation.StringRes
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

enum class Sport(@param:StringRes @get:StringRes val label: Int) {
    CYCLING(R.string.sport_cycling),
    RUNNING(R.string.sport_running),
    WALKING(R.string.sport_walking),
}

enum class WorkoutStatus { RECORDING, PAUSED, FINISHED }

internal sealed interface LibraryItem {
    val id: Long
    val name: String
    val description: String
    val favorite: Boolean
    val distanceMeters: Double
}

@Entity
data class Workout(
    @PrimaryKey(autoGenerate = true) override val id: Long = 0,
    val sport: Sport,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val status: WorkoutStatus = WorkoutStatus.RECORDING,
    val segment: Int = 0,
    val activeMillis: Long = 0,
    override val distanceMeters: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val imported: Boolean = false,
    @ColumnInfo(defaultValue = "''") override val name: String = "",
    @ColumnInfo(defaultValue = "''") override val description: String = "",
    @ColumnInfo(defaultValue = "0") override val favorite: Boolean = false,
) : LibraryItem

// Since Room v2, GPX stores the earliest and latest valid point times, or the import time and a null finish.
internal val Workout.activityTimeMillis: Long?
    get() = startedAt.takeUnless { imported && finishedAt == null }

internal val Workout.measuredActiveMillis: Long?
    get() = activeMillis.takeUnless { imported && it == 0L }

internal fun Workout.matchesPeriod(startInclusive: Long?, endExclusive: Long?): Boolean {
    if (status != WorkoutStatus.FINISHED) return false
    val time = activityTimeMillis ?: return startInclusive == null && endExclusive == null
    return (startInclusive == null || time >= startInclusive) && (endExclusive == null || time < endExclusive)
}

@Entity(
    foreignKeys = [ForeignKey(
        entity = Workout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId")],
)
data class TrackPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val segment: Int,
    val recordedAt: Long,
    val activeMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Double?,
)

@Dao
internal interface WorkoutDao {
    @Query("SELECT * FROM Workout WHERE status != 'FINISHED' ORDER BY id DESC LIMIT 1")
    fun observeOpenWorkout(): Flow<Workout?>

    @Query("SELECT * FROM Workout WHERE status != 'FINISHED' ORDER BY id DESC LIMIT 1")
    suspend fun openWorkout(): Workout?

    @Query("SELECT * FROM Workout WHERE status = 'FINISHED' ORDER BY startedAt DESC, id DESC")
    fun observeHistory(): Flow<List<Workout>>

    @Query("SELECT id FROM Workout WHERE status = 'FINISHED' ORDER BY id")
    suspend fun finishedIds(): List<Long>

    @Query("SELECT id, sport, startedAt, name, distanceMeters FROM Workout WHERE status = 'FINISHED' ORDER BY id")
    suspend fun stravaStarts(): List<StravaStart>

    @Query("SELECT * FROM Workout WHERE status = 'FINISHED' AND startedAt = :start")
    suspend fun finishedAtStart(start: Long): List<Workout>

    @Query("SELECT * FROM Workout WHERE id = :workoutId AND status = 'FINISHED'")
    suspend fun finishedWorkout(workoutId: Long): Workout?

    @Query("SELECT * FROM Workout WHERE status = 'FINISHED' AND imported = 0 AND sport = :sport " +
        "AND (startedAt < :start OR (startedAt = :start AND id < :id)) ORDER BY startedAt, id")
    suspend fun earlierRecordings(sport: Sport, start: Long, id: Long): List<Workout>

    @Query("SELECT * FROM RetainedRecord ORDER BY startedAt")
    suspend fun retainedRecords(): List<RetainedRecord>

    @Insert
    suspend fun retain(records: List<RetainedRecord>)

    @Query("""SELECT p.workoutId AS id, p.latitude, p.longitude FROM Workout w
        JOIN TrackPoint p ON p.id = (
            SELECT a.id FROM TrackPoint a JOIN TrackPoint b ON b.id = (
                SELECT MIN(id) FROM TrackPoint WHERE workoutId = a.workoutId AND id > a.id
            )
            WHERE a.workoutId = w.id AND a.segment = b.segment
              AND (w.imported OR b.activeMillis - a.activeMillis <= :maxGap)
              AND (a.latitude != b.latitude OR a.longitude != b.longitude)
            ORDER BY a.id LIMIT 1
        ) WHERE w.status = 'FINISHED'""")
    suspend fun routeStarts(maxGap: Long): List<RouteStart>

    @Query("SELECT * FROM TrackPoint WHERE workoutId = :workoutId ORDER BY id")
    fun observeTrackPoints(workoutId: Long): Flow<List<TrackPoint>>

    @Query("SELECT TrackPoint.* FROM TrackPoint JOIN Workout ON Workout.id = TrackPoint.workoutId " +
        "WHERE Workout.id = :workoutId AND Workout.status = 'FINISHED' ORDER BY TrackPoint.id")
    suspend fun finishedTrackPoints(workoutId: Long): List<TrackPoint>

    @Query("UPDATE Workout SET sport = :sport WHERE id = :workoutId AND status = 'FINISHED'")
    suspend fun updateFinishedSport(workoutId: Long, sport: Sport): Int

    @Query("UPDATE Workout SET name = :name, description = :description WHERE id = :id AND status = 'FINISHED'")
    suspend fun editDetails(id: Long, name: String, description: String): Int

    @Query("UPDATE Workout SET favorite = NOT favorite WHERE id = :id AND status = 'FINISHED'")
    suspend fun toggleFavorite(id: Long): Int

    @Query("DELETE FROM Workout WHERE id = :workoutId AND status = 'FINISHED'")
    suspend fun deleteFinishedWorkout(workoutId: Long): Int

    @Insert
    suspend fun insert(workout: Workout): Long

    @Insert
    suspend fun insert(point: TrackPoint)

    @Insert
    suspend fun insert(points: List<TrackPoint>)

    @Update
    suspend fun update(workout: Workout)
}

@TypeConverters(GoalDates::class, RecordEvents::class)
@Database(
    entities = [
        Workout::class, TrackPoint::class, SavedItinerary::class, MemoryEntry::class, VideoPresentation::class,
        MonthlyGoal::class, GoalContribution::class, RetainedRecord::class,
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class WorkoutDatabase : RoomDatabase() {
    internal abstract fun workouts(): WorkoutDao
    internal abstract fun itineraries(): ItineraryDao
    internal abstract fun memories(): MemoryDao
    internal abstract fun goals(): GoalDao
}

class TrackingApp : Application() {
    override fun onCreate() {
        super.onCreate()
        appLanguage.value = readLanguage()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        appLanguage.value = readLanguage()
    }

    val database by lazy {
        Room.databaseBuilder(this, WorkoutDatabase::class.java, "workouts.db").build()
    }
    internal val liveRecording = MutableStateFlow<LiveRecording?>(null)
    internal val monthlyGoals by lazy { MonthlyGoalStore(database) }
    internal val recordingError = MutableStateFlow<Int?>(null)
    internal val offlineMaps by lazy { OfflineMaps(this) }
}
