package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle

/**
 * What the owner counted during the current timer run and whether its result is already stored.
 * [block] is the block [rounds] belong to; a count is never shown on another block or workout.
 */
data class RunProgress(
  val workoutId: String,
  val block: Int,
  val rounds: Int,
  val draft: SavedTimerDraft? = null,
)

/**
 * Marks the timer draft of [block] as stored. [runStartedAtNanos] identifies the timer run that
 * measured it (`TimerStatus.startedAtNanos`), so the finish of another run is never taken for this
 * one.
 */
data class SavedTimerDraft(val block: Int, val runStartedAtNanos: Long?)

/**
 * Holds the [RunProgress] of the single active timer run. The timer outlives the run screen, so the
 * host supplies a store that outlives it too (#620). Calls come from the main thread.
 */
interface RunProgressStore {
  fun load(): RunProgress?

  fun save(progress: RunProgress)
}

/**
 * Keeps the progress of [workoutId] only as long as its navigation entry: it survives rotation and
 * process death, but not leaving the screen. For hosts without a process-wide timer, such as
 * previews.
 */
internal class SavedStateRunProgressStore(
  private val savedState: SavedStateHandle,
  private val workoutId: String,
) : RunProgressStore {
  override fun load(): RunProgress? {
    val block = savedState.get<Int>(KEY_ROUNDS_BLOCK) ?: return null
    val draft =
      savedState.get<Int>(KEY_TIMER_DRAFT)?.let {
        SavedTimerDraft(it, savedState.get<Long>(KEY_TIMER_DRAFT_RUN))
      }
    return RunProgress(workoutId, block, savedState.get<Int>(KEY_ROUNDS) ?: 0, draft)
  }

  override fun save(progress: RunProgress) {
    savedState[KEY_ROUNDS_BLOCK] = progress.block
    savedState[KEY_ROUNDS] = progress.rounds
    val draft = progress.draft
    if (draft == null) savedState.remove<Int>(KEY_TIMER_DRAFT)
    else savedState[KEY_TIMER_DRAFT] = draft.block
    val run = draft?.runStartedAtNanos
    if (run == null) savedState.remove<Long>(KEY_TIMER_DRAFT_RUN)
    else savedState[KEY_TIMER_DRAFT_RUN] = run
  }

  private companion object {
    const val KEY_ROUNDS = "run_rounds"
    const val KEY_ROUNDS_BLOCK = "run_rounds_block"
    const val KEY_TIMER_DRAFT = "run_timer_draft"
    const val KEY_TIMER_DRAFT_RUN = "run_timer_draft_run"
  }
}
