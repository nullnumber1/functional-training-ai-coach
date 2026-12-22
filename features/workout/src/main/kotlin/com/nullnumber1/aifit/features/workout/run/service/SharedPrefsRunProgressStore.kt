package com.nullnumber1.aifit.features.workout.run.service

import android.content.Context
import androidx.core.content.edit
import com.nullnumber1.aifit.features.workout.run.vm.RunProgress
import com.nullnumber1.aifit.features.workout.run.vm.RunProgressStore
import com.nullnumber1.aifit.features.workout.run.vm.SavedTimerDraft

/**
 * Keeps the counted rounds next to the timer snapshot, in the same preferences file.
 * [SharedPrefsTimerSnapshotStore.clear] empties that file, so the progress lives exactly as long as
 * the run it describes: it survives leaving the screen and process death, and goes away when the
 * timer is stopped, also from the notification, or when its snapshot is discarded. Progress from
 * another boot is ignored by the same rule as the snapshot.
 */
class SharedPrefsRunProgressStore(context: Context) : RunProgressStore {
  private val app = context.applicationContext
  private val prefs = app.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE)

  override fun load(): RunProgress? {
    val sameBoot = prefs.getInt(TIMER_BOOT_KEY, NO_BOOT) == (bootCount(app) ?: NO_BOOT)
    return prefs
      .getString(KEY_WORKOUT, null)
      ?.takeIf { sameBoot }
      ?.let { workoutId ->
        RunProgress(
          workoutId = workoutId,
          block = prefs.getInt(KEY_BLOCK, 0),
          rounds = prefs.getInt(KEY_ROUNDS, 0),
          draft = loadDraft(),
        )
      }
  }

  private fun loadDraft(): SavedTimerDraft? =
    if (prefs.contains(KEY_DRAFT_BLOCK)) {
      val run = if (prefs.contains(KEY_DRAFT_RUN)) prefs.getLong(KEY_DRAFT_RUN, 0L) else null
      SavedTimerDraft(prefs.getInt(KEY_DRAFT_BLOCK, 0), run)
    } else {
      null
    }

  override fun save(progress: RunProgress) {
    val draft = progress.draft
    val run = draft?.runStartedAtNanos
    prefs.edit {
      putString(KEY_WORKOUT, progress.workoutId)
      putInt(KEY_BLOCK, progress.block)
      putInt(KEY_ROUNDS, progress.rounds)
      if (draft == null) remove(KEY_DRAFT_BLOCK) else putInt(KEY_DRAFT_BLOCK, draft.block)
      if (run == null) remove(KEY_DRAFT_RUN) else putLong(KEY_DRAFT_RUN, run)
    }
  }

  private companion object {
    const val KEY_WORKOUT = "progress_workout"
    const val KEY_BLOCK = "progress_block"
    const val KEY_ROUNDS = "progress_rounds"
    const val KEY_DRAFT_BLOCK = "progress_draft_block"
    const val KEY_DRAFT_RUN = "progress_draft_run"
  }
}
