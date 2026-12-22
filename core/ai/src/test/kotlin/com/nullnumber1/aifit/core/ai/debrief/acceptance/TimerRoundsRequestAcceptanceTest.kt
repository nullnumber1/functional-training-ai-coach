package com.nullnumber1.aifit.core.ai.debrief.acceptance

import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.debrief.AlwaysOnline
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.debrief.ProcessPendingDebriefs
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private val noTimer = TimerSpec(null, null, null, null, null, null)

private fun timedPlan(format: BlockFormat, timer: TimerSpec, item: Item) =
  WorkoutPlan(
    title = "Synthetic session",
    rationale = "",
    estimatedMinutes = 60,
    blocks = listOf(Block(BlockKind.Metcon, format, timer, listOf(item), null)),
  )

/** A 400 m run in a block of intervals. */
private fun intervalRun(sets: Int?, rounds: Int?) =
  timedPlan(
    BlockFormat.Intervals,
    noTimer.copy(workSec = 95, restSec = 35, rounds = rounds),
    plannedItem("outdoor_run", sets = sets, distanceM = 400),
  )

/** An exercise that is not a run and has no sets, as in a timed block. */
private val squats = plannedItem("synthetic_squat", sets = null, reps = 15)

/** The plan as the provider reads it. */
private fun planText(messages: List<ChatMessage>): String =
  messages
    .last { it.role == ChatRole.USER }
    .content
    .substringAfter("## Plan")
    .substringBefore("\n## ")

/** The number written next to [word], as "repeats=6", "repeats: 6" or "6 repeats". */
private fun String.numberOf(word: String): Int? {
  val after = Regex("""(?i)\b${word}s?\s*[=:]?\s*(\d+)\b""").find(this)
  val before = Regex("""(?i)\b(\d+) ${word}s?\b""").find(this)
  return (after ?: before)?.groupValues?.get(1)?.toInt()
}

/** The value is written in seconds, as "time=870s" in the rest of the request. */
private fun String.hasSeconds(value: Int): Boolean =
  Regex("""\b$value ?(s|sec|seconds)\b""").containsMatchIn(this)

/**
 * Acceptance tests of #672 on the text that reaches the provider: the plan carries the timer of
 * each block and the number of repeats of a run, so that "as planned" can be turned into a total.
 */
class TimerRoundsRequestAcceptanceTest {
  @Test
  fun `a run without sets is sent with the rounds of its block and as many repeats`() = runTest {
    val plan = requestedPlan(intervalRun(sets = null, rounds = 6))

    assertEquals(6, plan.numberOf("round"), plan)
    assertEquals(6, plan.repeatsOfRun(), plan)
  }

  @Test
  fun `an item without sets is not described as zero sets`() = runTest {
    val run = requestedPlan(intervalRun(sets = null, rounds = 6))
    val other =
      requestedPlan(timedPlan(BlockFormat.Amrap, noTimer.copy(durationSec = 1_230), squats))

    assertFalse("sets=0" in run, run)
    assertFalse("sets=0" in other, other)
    assertTrue("reps=15" in other, other)
  }

  @Test
  fun `the sets of a run win over the rounds of its block`() = runTest {
    val plan = requestedPlan(intervalRun(sets = 3, rounds = 5))

    assertEquals(3, plan.repeatsOfRun(), plan)
    assertEquals(5, plan.numberOf("round"), plan)
  }

  @Test
  fun `a run without sets and rounds is one repeat`() = runTest {
    val plan = requestedPlan(intervalRun(sets = null, rounds = null))

    assertEquals(1, plan.repeatsOfRun(), plan)
  }

  @Test
  fun `a run without sets in a block of zero rounds is one repeat`() = runTest {
    val plan = requestedPlan(intervalRun(sets = null, rounds = 0))

    assertEquals(1, plan.repeatsOfRun(), plan)
  }

  @Test
  fun `a run with four sets has four repeats`() = runTest {
    val plan = requestedPlan(fourSets())

    assertEquals(4, plan.repeatsOfRun(), plan)
  }

  @Test
  fun `a run with four sets keeps a line for each set`() = runTest {
    val plan = requestedPlan(fourSets())

    val sets = plan.lines().filter { it.trim().startsWith("Set ") }
    assertEquals(4, sets.size, plan)
    assertTrue(sets.all { "distance=400m" in it }, plan)
  }

  @Test
  fun `the EMOM timer is sent`() = runTest {
    val timer = noTimer.copy(intervalSec = 75, rounds = 11)

    val plan = requestedPlan(timedPlan(BlockFormat.Emom, timer, squats))

    assertTrue(plan.hasSeconds(75), plan)
    assertEquals(11, plan.numberOf("round"), plan)
  }

  @Test
  fun `the timer of intervals is sent`() = runTest {
    val timer = noTimer.copy(workSec = 45, restSec = 25, rounds = 7)

    val plan = requestedPlan(timedPlan(BlockFormat.Intervals, timer, squats))

    assertTrue(plan.hasSeconds(45), plan)
    assertTrue(plan.hasSeconds(25), plan)
    assertEquals(7, plan.numberOf("round"), plan)
  }

  @Test
  fun `the Tabata timer is sent together with a rest of zero seconds`() = runTest {
    val timer = noTimer.copy(workSec = 20, restSec = 0, rounds = 8)

    val plan = requestedPlan(timedPlan(BlockFormat.Tabata, timer, squats))

    assertTrue(plan.hasSeconds(20), plan)
    assertTrue(plan.hasSeconds(0), plan)
    assertEquals(8, plan.numberOf("round"), plan)
  }

  @Test
  fun `the AMRAP timer is sent without the values it does not have`() = runTest {
    val timer = noTimer.copy(durationSec = 1_230)

    val plan = requestedPlan(timedPlan(BlockFormat.Amrap, timer, squats))

    assertTrue(plan.hasSeconds(1_230), plan)
    assertNoWords(plan, "round", "rest", "work", "interval", "cap")
  }

  @Test
  fun `the time cap is sent without the values it does not have`() = runTest {
    val timer = noTimer.copy(timeCapSec = 930)

    val plan = requestedPlan(timedPlan(BlockFormat.ForTime, timer, squats))

    assertTrue(plan.hasSeconds(930), plan)
    assertNoWords(plan, "round", "rest", "work", "interval", "duration")
  }

  @Test
  fun `a block without timer values says nothing about a timer`() = runTest {
    val item = plannedItem("synthetic_squat", sets = 3, reps = 5)

    val plan = requestedPlan(timedPlan(BlockFormat.Sets, noTimer, item))

    assertNoWords(plan, "timer", "round", "rest", "work", "interval", "cap", "duration")
  }

  @Test
  fun `the review path and the pending debrief send the same plan`() = runTest {
    val workout = intervalRun(sets = null, rounds = 6)
    val pending = RunTotalProvider(DebriefResult())

    assertEquals(1, pendingDebriefs(workout, pending)())

    assertEquals(1, pending.requests.size)
    val plan = planText(pending.requests[0])
    assertEquals(requestedPlan(workout), plan)
    assertEquals(6, plan.repeatsOfRun(), plan)
  }

  @Test
  fun `after a dropped request the pending debrief sends the same rounds again`() = runTest {
    val provider = RunTotalProvider(null, DebriefResult())
    val process = pendingDebriefs(intervalRun(sets = null, rounds = 6), provider)

    assertEquals(0, process())
    assertEquals(1, process())

    assertEquals(2, provider.requests.size)
    val plans = provider.requests.map { planText(it) }
    assertEquals(plans[0], plans[1])
    assertEquals(6, plans[1].numberOf("round"), plans[1])
  }

  private fun fourSets() =
    timedPlan(
      BlockFormat.Sets,
      noTimer,
      plannedItem("outdoor_run", sets = 4, distanceM = 400),
    )

  /** The plan in the request that Continue sends. */
  private suspend fun requestedPlan(plan: WorkoutPlan): String {
    val provider = RunTotalProvider(DebriefResult())
    val runner =
      ExtractDebriefFactory(runTotalSettings, ChatClientProvider { provider }).create(plan)
    runner(DebriefExchange("All as planned."))
    assertEquals(1, provider.requests.size)
    return planText(provider.requests[0])
  }

  private fun pendingDebriefs(plan: WorkoutPlan, provider: RunTotalProvider) =
    ProcessPendingDebriefs(
      PendingRunTotal(plan),
      runTotalSettings,
      FakeCatalog(emptyList()),
      ChatClientProvider { provider },
      AlwaysOnline,
    )

  private fun String.repeatsOfRun(): Int? = substringAfter("Item 0:").numberOf("repeat")

  private fun assertNoWords(plan: String, vararg words: String) {
    val found = words.filter { plan.contains(it, ignoreCase = true) }
    assertEquals(emptyList(), found, plan)
    assertFalse("null" in plan, plan)
  }
}
