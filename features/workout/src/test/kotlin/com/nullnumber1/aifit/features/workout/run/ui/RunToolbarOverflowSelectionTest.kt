package com.nullnumber1.aifit.features.workout.run.ui

import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Test

/**
 * Controlled-width coverage of [splitActions] for every run action set: strength, AMRAP and For
 * Time, on a middle and on the last block, with one, two and three actions in the menu.
 */
class RunToolbarOverflowSelectionTest {
  @Test
  fun `overflow reserve applies only once an action is hidden`() {
    val all = ROUND_WIDTH + AppTheme.spacing.xs + FINISH_WIDTH + AppTheme.spacing.xs + NEXT_WIDTH
    val fits = splitActions(timedMiddle(), listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH), all, all)
    assertEquals(listOf(ADD_ROUND, FINISH, NEXT_BLOCK), labels(fits.visible))
    val reserve = NEXT_WIDTH
    val squeezed =
      splitActions(
        timedMiddle(),
        listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH),
        ROUND_WIDTH + AppTheme.spacing.xs + NEXT_WIDTH,
        reserve,
      )
    assertEquals(listOf(ADD_ROUND), labels(squeezed.visible))
    assertEquals(listOf(FINISH, NEXT_BLOCK), labels(squeezed.hidden))
  }

  @Test
  fun `strength middle block with one overflowing action keeps next block`() {
    val split =
      splitActions(
        strengthMiddle(),
        listOf(FINISH_WIDTH, NEXT_WIDTH),
        NEXT_WIDTH + AppTheme.spacing.xs,
      )
    assertEquals(listOf(NEXT_BLOCK), labels(split.visible))
    assertEquals(listOf(FINISH), labels(split.hidden))
  }

  @Test
  fun `strength middle block with two overflowing actions drops early finish first`() {
    val split = splitActions(strengthMiddle(), listOf(FINISH_WIDTH, NEXT_WIDTH), 0.dpWidth())
    assertEquals(emptyList(), labels(split.visible))
    assertEquals(listOf(FINISH, NEXT_BLOCK), labels(split.hidden))
  }

  @Test
  fun `amrap middle block with one overflowing action keeps add round and next block`() {
    val split =
      splitActions(
        timedMiddle(),
        listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH),
        ROUND_WIDTH + AppTheme.spacing.xs + NEXT_WIDTH,
      )
    assertEquals(listOf(ADD_ROUND, NEXT_BLOCK), labels(split.visible))
    assertEquals(listOf(FINISH), labels(split.hidden))
  }

  @Test
  fun `amrap middle block with two overflowing actions drops next block before add round`() {
    val split =
      splitActions(timedMiddle(), listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH), ROUND_WIDTH)
    assertEquals(listOf(ADD_ROUND), labels(split.visible))
    assertEquals(listOf(FINISH, NEXT_BLOCK), labels(split.hidden))
  }

  @Test
  fun `amrap middle block with three overflowing actions orders the menu by priority`() {
    val split =
      splitActions(timedMiddle(), listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH), 0.dpWidth())
    assertEquals(emptyList(), labels(split.visible))
    assertEquals(listOf(FINISH, NEXT_BLOCK, ADD_ROUND), labels(split.hidden))
  }

  @Test
  fun `for time middle block uses the same add round preference`() {
    val split =
      splitActions(timedMiddle(), listOf(ROUND_WIDTH, FINISH_WIDTH, NEXT_WIDTH), ROUND_WIDTH)
    assertEquals(listOf(ADD_ROUND), labels(split.visible))
    assertEquals(listOf(FINISH, NEXT_BLOCK), labels(split.hidden))
  }

  @Test
  fun `amrap last block keeps finish workout and overflows add round`() {
    val split = splitActions(timedLast(), listOf(ROUND_WIDTH, FINISH_WORKOUT_WIDTH), ROUND_WIDTH)
    assertEquals(listOf(FINISH_WORKOUT), labels(split.visible))
    assertEquals(listOf(ADD_ROUND), labels(split.hidden))
  }

  @Test
  fun `for time last block never hides finish workout even without room`() {
    val split = splitActions(timedLast(), listOf(ROUND_WIDTH, FINISH_WORKOUT_WIDTH), 0.dpWidth())
    assertEquals(listOf(FINISH_WORKOUT), labels(split.visible))
    assertEquals(listOf(ADD_ROUND), labels(split.hidden))
  }

  @Test
  fun `strength last block keeps its only action`() {
    val split = splitActions(listOf(finishWorkout()), listOf(FINISH_WORKOUT_WIDTH), 0.dpWidth())
    assertEquals(listOf(FINISH_WORKOUT), labels(split.visible))
    assertEquals(emptyList(), labels(split.hidden))
  }

  private fun strengthMiddle() = listOf(finish(), nextBlock())

  private fun timedMiddle() = listOf(addRound(), finish(), nextBlock())

  private fun timedLast() = listOf(addRound(), finishWorkout())

  private fun addRound() = RunAction(ADD_ROUND, {}, PRIORITY_ADD_ROUND)

  private fun finish() = RunAction(FINISH, {}, PRIORITY_EARLY_FINISH)

  private fun nextBlock() = RunAction(NEXT_BLOCK, {}, PRIORITY_NEXT_BLOCK)

  private fun finishWorkout() =
    RunAction(FINISH_WORKOUT, {}, PRIORITY_FINISH_WORKOUT, allowWrap = true)

  private fun labels(actions: List<RunAction>) = actions.map { it.label }

  /** Zero as a token multiple, keeping the test free of raw dp. */
  private fun Int.dpWidth() = AppTheme.spacing.xs * this
}

private const val ADD_ROUND = "Add round"
private const val FINISH = "Finish"
private const val NEXT_BLOCK = "Next block"
private const val FINISH_WORKOUT = "Finish workout"
private val ROUND_WIDTH = AppTheme.sizes.primaryAction * 2
private val FINISH_WIDTH = AppTheme.sizes.primaryAction
private val NEXT_WIDTH = AppTheme.sizes.primaryAction * 3
private val FINISH_WORKOUT_WIDTH = AppTheme.sizes.primaryAction * 5
