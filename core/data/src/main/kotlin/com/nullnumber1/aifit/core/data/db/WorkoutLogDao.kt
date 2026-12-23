package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * Facts, feedback and the debrief draft of `WorkoutRepository` (#57); read back through
 * [WorkoutDao.get].
 */
@Dao
interface WorkoutLogDao {
  /** `logSet`, `replaceAll`: upsert by (workout, block, item, set). */
  @Upsert suspend fun upsertSetLog(log: SetLogEntity)

  /** `saveMetconResult`, `replaceAll`: upsert by (workout, block). */
  @Upsert suspend fun upsertMetconResult(result: MetconResultEntity)

  /** `complete`, `replaceAll`. */
  @Upsert suspend fun upsertFeedback(feedback: FeedbackEntity)

  /** `restart` (#372): drop one workout's facts without touching its plan or edits. */
  @Query("DELETE FROM set_log WHERE workout_id = :workoutId")
  suspend fun deleteSetLogs(workoutId: String)

  /** `restart` (#372): drop one workout's metcon results. */
  @Query("DELETE FROM metcon_result WHERE workout_id = :workoutId")
  suspend fun deleteMetconResults(workoutId: String)

  /** `debriefDraft`. */
  @Query("SELECT * FROM debrief_draft WHERE workout_id = :workoutId")
  suspend fun debriefDraft(workoutId: String): DebriefDraftEntity?

  /** `saveDebriefDraft`. */
  @Upsert suspend fun upsertDebriefDraft(draft: DebriefDraftEntity)

  /** `complete`, `completePendingDebrief`, `cancel`, `restart`: the form has served its purpose. */
  @Query("DELETE FROM debrief_draft WHERE workout_id = :workoutId")
  suspend fun deleteDebriefDraft(workoutId: String)
}
