package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals

/** The plan text of the debrief request (#672). */
class DebriefMessagesTest {
  @Test
  fun `intervals write their timer and the repeats of a run without sets`() {
    assertEquals(
      """
      Block 0: Metcon Intervals
        Timer: work=120s rest=60s rounds=6
        Item 0: "outdoor_run" planned repeats=6 distance=400m
      """
        .trimIndent(),
      planText(BlockFormat.Intervals, TimerSpec(null, null, null, 120, 60, 6), run(sets = null)),
    )
  }

  @Test
  fun `a run with sets keeps its set lines and a block without a timer has no timer line`() {
    assertEquals(
      """
      Block 0: Metcon Sets
        Item 0: "outdoor_run" planned sets=2 repeats=2 distance=400m
          Set 0: planned distance=400m
          Set 1: planned distance=400m
      """
        .trimIndent(),
      planText(BlockFormat.Sets, noTimer, run(sets = 2)),
    )
  }

  @Test
  fun `an item without sets and dose has no planned values`() {
    val item = Item("Pullups", null, null, null, null, null, null, null, null, null)

    assertEquals(
      """
      Block 0: Metcon Amrap
        Timer: duration=600s
        Item 0: "Pullups"
      """
        .trimIndent(),
      planText(BlockFormat.Amrap, noTimer.copy(durationSec = 600), item),
    )
  }

  @Test
  fun `the cap and the interval have their own names and a zero rest is written`() {
    assertEquals(
      "  Timer: timeCap=900s",
      planText(BlockFormat.ForTime, noTimer.copy(timeCapSec = 900), run(sets = 1)).lines()[1],
    )
    assertEquals(
      "  Timer: interval=60s rounds=10",
      planText(BlockFormat.Emom, noTimer.copy(intervalSec = 60, rounds = 10), run(sets = null))
        .lines()[1],
    )
    assertEquals(
      "  Timer: work=20s rest=0s rounds=8",
      planText(BlockFormat.Tabata, TimerSpec(null, null, null, 20, 0, 8), run(sets = null))
        .lines()[1],
    )
  }

  private val noTimer = TimerSpec(null, null, null, null, null, null)

  private fun run(sets: Int?) =
    Item("outdoor_run", null, sets, null, null, 400, null, null, null, null)

  private fun planText(format: BlockFormat, timer: TimerSpec, item: Item): String {
    val plan =
      WorkoutPlan(
        title = "Synthetic",
        rationale = "",
        estimatedMinutes = 30,
        blocks = listOf(Block(BlockKind.Metcon, format, timer, listOf(item), null)),
      )
    val messages =
      DebriefMessages.build(DebriefInput(plan, DebriefExchange("All as planned.")), false)
    return messages
      .single { it.role == ChatRole.USER }
      .content
      .substringAfter("## Plan with zero-based indices\n")
      .substringBefore("\n\n## Timer drafts")
  }
}
