package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Read and write declarations of [WorkoutDao], kept apart so each interface stays within the detekt
 * function-count limit. Status literals are the `@SerialName` values.
 */
interface WorkoutDaoBase {
  /** `observeAll`: newest first. */
  @Transaction
  @Query("SELECT * FROM workout ORDER BY created_at DESC")
  fun observeAll(): Flow<List<WorkoutWithDetails>>

  /** `observe(id)`. */
  @Transaction
  @Query("SELECT * FROM workout WHERE id = :id")
  fun observe(id: String): Flow<WorkoutWithDetails?>

  /** `get(id)`. */
  @Transaction
  @Query("SELECT * FROM workout WHERE id = :id")
  suspend fun get(id: String): WorkoutWithDetails?

  /** `observeNext`: the newest in-progress workout, otherwise the newest generated one. */
  @Transaction
  @Query(
    """
    SELECT * FROM workout WHERE status IN ('in_progress', 'generated')
    ORDER BY CASE status WHEN 'in_progress' THEN 0 ELSE 1 END, created_at DESC
    LIMIT 1
    """,
  )
  fun observeNext(): Flow<WorkoutWithDetails?>

  /** `recent(limit)`: completed only, latest completion first. */
  @Transaction
  @Query("SELECT * FROM workout WHERE status = 'completed' ORDER BY completed_at DESC LIMIT :limit")
  suspend fun recent(limit: Int): List<WorkoutWithDetails>

  /** `completedCount`. */
  @Query("SELECT COUNT(*) FROM workout WHERE status = 'completed'")
  suspend fun completedCount(): Int

  /** `all` (export): oldest first. */
  @Transaction
  @Query("SELECT * FROM workout ORDER BY created_at ASC")
  suspend fun all(): List<WorkoutWithDetails>

  /** `createGenerated`, `replaceAll`. */
  @Insert suspend fun insert(workout: WorkoutEntity)

  /**
   * `applyEdit` (plan), `start`, `markBlockCompleted`, `complete`, `cancel`. Inside write
   * transactions read the current row with [get].
   */
  @Update suspend fun update(workout: WorkoutEntity)

  /** `createGenerated`: only one generated workout stays (F9). */
  @Query("UPDATE workout SET status = 'cancelled' WHERE status = 'generated' AND id != :keepId")
  suspend fun cancelGeneratedExcept(keepId: String)

  /** `replaceAll`: children go with their workouts by ON DELETE CASCADE. */
  @Query("DELETE FROM workout") suspend fun deleteAll()
}

/**
 * Workout rows of `WorkoutRepository` (#57): reading whole records, status, plan and completed
 * blocks. Facts and feedback are in [WorkoutLogDao], edits in [WorkoutEditDao].
 */
@Dao
interface WorkoutDao : WorkoutDaoBase {
  /** `delete`: one workout; children go with it by ON DELETE CASCADE (#403). */
  @Query("DELETE FROM workout WHERE id = :id") suspend fun delete(id: String)

  /** `start`, `restart`, `createRunSession`: a workout in progress other than [id] (F7). */
  @Query("SELECT id FROM workout WHERE status = 'in_progress' AND id != :id LIMIT 1")
  suspend fun otherInProgressId(id: String): String?

  /** Ids of the completed workouts in the order of [recent]: latest completion first. */
  @Query("SELECT id FROM workout WHERE status = 'completed' ORDER BY completed_at DESC")
  suspend fun completedIds(): List<String>

  /** `pendingDebrief`: completed workouts whose facts are still waiting for extraction (F19). */
  @Transaction
  @Query(
    "SELECT * FROM workout WHERE status = 'completed' AND debrief_pending = 1 " +
      "ORDER BY completed_at DESC",
  )
  suspend fun pendingDebrief(): List<WorkoutWithDetails>
}
