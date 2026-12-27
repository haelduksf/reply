package org.strawberryfoundations.reply.room.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.strawberryfoundations.reply.room.entities.CompletedWorkout

@Dao
interface CompletedWorkoutDao {
    @Query("SELECT * FROM completed_workouts WHERE deleted_at IS NULL ORDER BY ended_at_ms DESC")
    fun getAll(): Flow<List<CompletedWorkout>>

    @Query("SELECT * FROM completed_workouts WHERE deleted_at IS NULL ORDER BY ended_at_ms DESC")
    suspend fun getAllOnce(): List<CompletedWorkout>

    @Query("SELECT * FROM completed_workouts")
    suspend fun getAllIncludingDeletedOnce(): List<CompletedWorkout>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(workout: CompletedWorkout): Long

    @Update
    suspend fun update(workout: CompletedWorkout)

    @Delete
    suspend fun delete(workout: CompletedWorkout)

    @Query("UPDATE completed_workouts SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM completed_workouts")
    suspend fun deleteAll()
}
