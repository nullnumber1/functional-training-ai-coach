package com.nullnumber1.aifit.core.data.workout

import com.nullnumber1.aifit.core.data.db.DebriefDraftEntity
import com.nullnumber1.aifit.core.data.db.FeedbackEntity
import com.nullnumber1.aifit.core.data.db.MetconResultEntity
import com.nullnumber1.aifit.core.data.db.SetLogEntity
import com.nullnumber1.aifit.core.data.db.WorkoutEditEntity
import com.nullnumber1.aifit.core.data.db.WorkoutEntity
import com.nullnumber1.aifit.core.data.db.WorkoutWithDetails
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord

/*
 * Room columns already hold domain values: Room's type converters use DbJson (Converters.kt), so no
 * second Json instance is created here. Child rows are sorted by key because Room's @Relation does
 * not guarantee an order. Edits are ordered by the auto-generated row id (insertion order): that is
 * the edit chain, while `at` may go backwards after a clock shift (D19).
 */

internal fun WorkoutWithDetails.toRecord(): WorkoutRecord =
  WorkoutRecord(
    id = workout.id,
    createdAt = workout.createdAt,
    status = workout.status,
    checkin = workout.checkin,
    plan = workout.plan,
    promptVersion = workout.promptVersion,
    edits =
      edits
        .sortedBy { it.id }
        .map { edit ->
          Edit(edit.at, edit.source, edit.feedbackText, edit.before, edit.after)
        },
    setLogs =
      setLogs
        .sortedWith(
          compareBy<SetLogEntity> { it.blockIndex }.thenBy { it.itemIndex }.thenBy { it.setIndex },
        )
        .map { log ->
          SetLog(
            log.blockIndex,
            log.itemIndex,
            log.setIndex,
            log.kg,
            log.reps,
            log.timeSec,
            log.done,
            log.distanceM,
            log.source,
          )
        },
    metconResults =
      metconResults
        .sortedBy { it.blockIndex }
        .map { result ->
          MetconResult(
            result.blockIndex,
            result.rounds,
            result.extraReps,
            result.timeSec,
            result.cappedOut,
            result.source,
          )
        },
    feedback = feedback?.let { Feedback(it.effort, it.howItWent, it.blockRatings, it.followUp) },
    completedAt = workout.completedAt,
    completedBlocks = workout.completedBlocks,
    startedAt = workout.startedAt,
    placeId = workout.placeId,
    debriefPending = workout.debriefPending,
  )

internal fun WorkoutRecord.toWorkoutEntity(): WorkoutEntity =
  WorkoutEntity(
    id = id,
    createdAt = createdAt,
    status = status,
    checkin = checkin,
    plan = plan,
    promptVersion = promptVersion,
    completedAt = completedAt,
    completedBlocks = completedBlocks,
    startedAt = startedAt,
    placeId = placeId,
    debriefPending = debriefPending,
  )

internal fun Edit.toEntity(workoutId: String): WorkoutEditEntity =
  WorkoutEditEntity(
    workoutId = workoutId,
    at = at,
    source = source,
    feedbackText = feedbackText,
    before = before,
    after = after,
  )

internal fun SetLog.toEntity(workoutId: String): SetLogEntity =
  SetLogEntity(
    workoutId = workoutId,
    blockIndex = blockIndex,
    itemIndex = itemIndex,
    setIndex = setIndex,
    kg = kg,
    reps = reps,
    timeSec = timeSec,
    done = done,
    distanceM = distanceM,
    source = source,
  )

internal fun MetconResult.toEntity(workoutId: String): MetconResultEntity =
  MetconResultEntity(
    workoutId = workoutId,
    blockIndex = blockIndex,
    rounds = rounds,
    extraReps = extraReps,
    timeSec = timeSec,
    cappedOut = cappedOut,
    source = source,
  )

internal fun DebriefDraft.toEntity(workoutId: String): DebriefDraftEntity =
  DebriefDraftEntity(
    workoutId = workoutId,
    effort = effort,
    howItWent = howItWent,
    blockRatings = blockRatings,
    revision = revision,
  )

internal fun Feedback.toEntity(workoutId: String): FeedbackEntity =
  FeedbackEntity(
    workoutId = workoutId,
    effort = effort,
    howItWent = howItWent,
    blockRatings = blockRatings,
    followUp = followUp,
  )
