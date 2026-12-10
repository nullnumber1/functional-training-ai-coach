package com.nullnumber1.aifit.core.data.workout

import androidx.room.withTransaction
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.model.history.WorkoutRecord

/**
 * Inserts a whole legacy record with its child rows, but only when its id is still free. The id
 * check and the insert share one transaction, so two seeders cannot both insert the same workout.
 */
internal class RoomWorkoutImporter(private val db: AifitDatabase) : WorkoutInserter {
  private val workouts = db.workoutDao()
  private val edits = db.workoutEditDao()
  private val logs = db.workoutLogDao()

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = db.withTransaction {
    if (workouts.get(record.id) != null) return@withTransaction false
    val stored = record.toStoredPrecision()
    workouts.insert(stored.toWorkoutEntity())
    stored.edits.forEach { edits.insert(it.toEntity(stored.id)) }
    stored.setLogs.forEach { logs.upsertSetLog(it.toEntity(stored.id)) }
    stored.metconResults.forEach { logs.upsertMetconResult(it.toEntity(stored.id)) }
    stored.feedback?.let { logs.upsertFeedback(it.toEntity(stored.id)) }
    true
  }
}
