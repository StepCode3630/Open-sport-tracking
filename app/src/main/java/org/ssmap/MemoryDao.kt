package org.ssmap

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

internal const val MEMORY_PHOTO_LIMIT = 500_000

@Entity(
    foreignKeys = [ForeignKey(
        entity = TrackPoint::class,
        parentColumns = ["id"],
        childColumns = ["pointId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("pointId")],
)
internal class MemoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val pointId: Long,
    val text: String,
    val category: String,
    val jpeg: ByteArray?,
)

internal data class WorkoutMemory(
    val id: Long = 0,
    val workoutId: Long,
    val pointId: Long,
    val latitude: Double,
    val longitude: Double,
    val text: String,
    val category: String,
    val hasPhoto: Boolean,
)

@Entity(
    foreignKeys = [ForeignKey(
        entity = Workout::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId")],
)
internal data class VideoPresentation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val name: String,
    val settings: String,
)

private const val MEMORIES = "SELECT m.id, p.workoutId, m.pointId, p.latitude, p.longitude, " +
    "m.text, m.category, m.jpeg IS NOT NULL AS hasPhoto FROM MemoryEntry m JOIN TrackPoint p ON p.id = m.pointId"

@Dao
internal abstract class MemoryDao {
    @Query("$MEMORIES WHERE p.workoutId = :workoutId ORDER BY m.pointId, m.id")
    abstract fun observe(workoutId: Long): Flow<List<WorkoutMemory>>

    @Query("$MEMORIES ORDER BY m.id DESC")
    abstract fun observeAll(): Flow<List<WorkoutMemory>>

    @Query("SELECT jpeg FROM MemoryEntry WHERE id = :id")
    abstract suspend fun photo(id: Long): ByteArray?

    @Query("SELECT jpeg FROM MemoryEntry WHERE id = :id")
    abstract fun observePhoto(id: Long): Flow<ByteArray?>

    @Query("SELECT EXISTS(SELECT 1 FROM TrackPoint p JOIN Workout w ON w.id = p.workoutId " +
        "WHERE p.id = :pointId AND w.id = :workoutId AND w.status = 'FINISHED' AND (:id = 0 OR " +
        "EXISTS(SELECT 1 FROM MemoryEntry m JOIN TrackPoint t ON t.id = m.pointId " +
        "WHERE m.id = :id AND t.workoutId = w.id)))")
    protected abstract suspend fun ownsMemoryAndPoint(workoutId: Long, id: Long, pointId: Long): Boolean

    @Insert
    protected abstract suspend fun insert(entry: MemoryEntry): Long

    @Update
    protected abstract suspend fun update(entry: MemoryEntry): Int

    @Transaction
    open suspend fun save(memory: WorkoutMemory, jpeg: ByteArray?): Long {
        require(memory.hasPhoto == (jpeg != null))
        require(jpeg?.let { it.size in 1 until MEMORY_PHOTO_LIMIT } ?: memory.text.isNotBlank())
        require(ownsMemoryAndPoint(memory.workoutId, memory.id, memory.pointId))
        val entry = MemoryEntry(memory.id, memory.pointId, memory.text.trim(), memory.category.trim(), jpeg)
        if (entry.id == 0L) return insert(entry)
        check(update(entry) == 1)
        return entry.id
    }

    @Query("DELETE FROM MemoryEntry WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("SELECT * FROM VideoPresentation WHERE workoutId = :workoutId ORDER BY id DESC")
    abstract fun observePresentations(workoutId: Long): Flow<List<VideoPresentation>>

    @Insert
    protected abstract suspend fun insert(presentation: VideoPresentation): Long

    @Query("UPDATE VideoPresentation SET name = :name, settings = :settings WHERE id = :id AND workoutId = :workoutId")
    protected abstract suspend fun update(id: Long, workoutId: Long, name: String, settings: String): Int

    suspend fun save(presentation: VideoPresentation): Long = with(presentation) {
        if (id == 0L) return@with insert(this)
        check(update(id, workoutId, name, settings) == 1)
        id
    }

    @Query("DELETE FROM VideoPresentation WHERE id = :id")
    abstract suspend fun deletePresentation(id: Long)
}
