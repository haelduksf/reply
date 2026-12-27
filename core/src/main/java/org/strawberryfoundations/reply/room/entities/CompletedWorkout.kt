package org.strawberryfoundations.reply.room.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Persisted summary record for a completed (or ended-with-sets) workout, grouping one or more
 * [WorkoutSession] rows into a single workout entry shown in the recent workouts list.
 */
@Serializable
@Entity(
    tableName = "completed_workouts",
    indices = [
        Index(value = ["ended_at_ms"])
    ]
)
data class CompletedWorkout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "is_completed_all") val isCompletedAll: Boolean,
    @ColumnInfo(name = "started_at_ms") val startedAtMs: Long,
    @ColumnInfo(name = "ended_at_ms") val endedAtMs: Long,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Long,
    @ColumnInfo(name = "exercises_completed") val exercisesCompleted: Int,
    @ColumnInfo(name = "total_exercises") val totalExercises: Int,
    @ColumnInfo(name = "total_sets") val totalSets: Int,
    @ColumnInfo(name = "total_reps") val totalReps: Int,
    @ColumnInfo(name = "total_timed_seconds") val totalTimedSeconds: Int,
    @ColumnInfo(name = "total_volume") val totalVolume: Double,
    @ColumnInfo(name = "weight_unit") val weightUnit: String,
    @ColumnInfo(name = "avg_heart_rate") val avgHeartRate: Int? = null,
    @ColumnInfo(name = "max_heart_rate") val maxHeartRate: Int? = null,
    @ColumnInfo(name = "session_ids_json") val sessionIdsJson: String = "[]",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_id", defaultValue = "") val syncId: String = UUID.randomUUID().toString()
)
