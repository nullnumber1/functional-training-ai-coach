package com.nullnumber1.aifit.core.data.workout

import androidx.room.withTransaction
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.WorkoutEntity
import com.nullnumber1.aifit.core.data.db.WorkoutWithDetails
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Instant

/** [DebriefCommands] backed by Room: one transaction per write, facts keyed by plan indices. */
internal class RoomDebriefCommands(private val db: AifitDatabase) : DebriefCommands {
  private val workouts = db.workoutDao()
  private val logs = db.workoutLogDao()

  override suspend fun completePendingDebrief(id: String, feedback: Feedback, at: Instant) =
    db.withTransaction {
      val current = requireWorkout(id).workout
      check(
        current.status == WorkoutStatus.Generated || current.status == WorkoutStatus.InProgress,
      ) {
        "Cannot complete a ${current.status} workout: $id"
      }
      workouts.update(
        current.copy(
          status = WorkoutStatus.Completed,
          completedAt = at.toStoredPrecision(),
          debriefPending = true,
        ),
      )
      logs.upsertFeedback(feedback.toEntity(id))
      logs.deleteDebriefDraft(id)
    }

  override suspend fun saveTimerDraft(id: String, result: MetconResult) = db.withTransaction {
    val workout = requireInProgress(id).workout
    require(result.blockIndex in workout.plan.blocks.indices) {
      "Block ${result.blockIndex} is outside the plan of $id"
    }
    logs.upsertMetconResult(result.copy(source = FactSource.Timer).toEntity(id))
  }

  override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) = db.withTransaction {
    val workout = requireInProgress(id).workout
    validate(workout, facts)
    replace(id, facts)
  }

  override suspend fun savePendingDebriefFacts(id: String, facts: DebriefFacts) =
    db.withTransaction {
      val details = requireWorkout(id)
      check(details.workout.status == WorkoutStatus.Completed) {
        "Cannot write debrief facts to a ${details.workout.status} workout: $id"
      }
      check(details.workout.debriefPending) { "Debrief is not pending for $id" }
      validate(details.workout, facts)
      replace(id, facts)
      workouts.update(details.workout.copy(debriefPending = false))
    }

  override suspend fun debriefDraft(id: String): DebriefDraft? =
    logs.debriefDraft(id)?.let {
      DebriefDraft(it.effort, it.howItWent, it.blockRatings, it.revision)
    }

  override suspend fun saveDebriefDraft(id: String, draft: DebriefDraft) = db.withTransaction {
    if (workouts.get(id)?.workout?.status == WorkoutStatus.InProgress) {
      logs.upsertDebriefDraft(draft.toEntity(id))
    }
  }

  private suspend fun requireWorkout(id: String): WorkoutWithDetails =
    workouts.get(id) ?: throw IllegalStateException("Workout not found: $id")

  private suspend fun requireInProgress(id: String): WorkoutWithDetails {
    val details = requireWorkout(id)
    check(details.workout.status == WorkoutStatus.InProgress) {
      "Workout $id is ${details.workout.status}, expected in progress"
    }
    return details
  }

  /** Facts point into the stored plan by zero-based indices (D17, D19). */
  private fun validate(workout: WorkoutEntity, facts: DebriefFacts) {
    facts.setLogs.forEach { log ->
      require(log.blockIndex in workout.plan.blocks.indices) {
        "Block ${log.blockIndex} is outside the plan of ${workout.id}"
      }
      require(log.itemIndex in workout.plan.blocks[log.blockIndex].items.indices) {
        "Item ${log.itemIndex} is outside block ${log.blockIndex} of ${workout.id}"
      }
    }
    facts.metconResults.forEach { result ->
      require(result.blockIndex in workout.plan.blocks.indices) {
        "Block ${result.blockIndex} is outside the plan of ${workout.id}"
      }
    }
  }

  private suspend fun replace(id: String, facts: DebriefFacts) {
    // Sets, runs and block results all come from the debrief now: no draft survives replacement.
    logs.deleteSetLogs(id)
    logs.deleteMetconResults(id)
    facts.setLogs.forEach { log ->
      logs.upsertSetLog(log.copy(source = FactSource.Debrief).toEntity(id))
    }
    facts.metconResults.forEach { result ->
      logs.upsertMetconResult(result.copy(source = FactSource.Debrief).toEntity(id))
    }
  }
}
