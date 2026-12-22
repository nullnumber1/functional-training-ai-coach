package com.nullnumber1.aifit.acceptance

import android.os.Looper
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowPausedLooper

internal const val RULE_FIRST = "Synthetic session one"
internal const val RULE_SECOND = "Synthetic session two"
internal const val RULE_PLACE = "rule-park"

internal val ruleTime: Instant = Instant.parse("2026-12-20T10:00:00Z")

private const val WAIT_NANOS = 15_000_000_000L
private const val POLL_MS = 10L
private const val SETTLE_NANOS = 400_000_000L

/** One AMRAP block, so its rounds can be counted. */
internal fun rulePlan(title: String): WorkoutPlan =
  WorkoutPlan(
    title = title,
    rationale = "Synthetic rationale.",
    estimatedMinutes = 40,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.Amrap,
          timer = TimerSpec(600, null, null, null, null, null),
          items = listOf(Item("Barbell_Squat", null, 3, 8, null, null, null, null, 90, null)),
          note = null,
        ),
      ),
  )

internal suspend fun WorkoutRepository.generateForRule(title: String, minute: Int): String =
  createGenerated(rulePlan(title), null, 1, ruleTime + minute.minutes)

/** The workout every test already has in progress. */
internal suspend fun WorkoutRepository.startFirst(): String {
  val id = generateForRule(RULE_FIRST, minute = 0)
  start(id)
  return id
}

internal suspend fun WorkoutRepository.freeRun(): String =
  createRunSession(rulePlan("Synthetic run"), RULE_PLACE, ruleTime + 5.minutes)

internal suspend fun WorkoutRepository.finishForRule(id: String) =
  complete(id, Feedback(6, null, emptyMap()), ruleTime + 60.minutes)

internal suspend fun WorkoutRepository.idsInProgress(): List<String> =
  all().filter { it.status == WorkoutStatus.InProgress }.map { it.id }

/** [action] throws as every other refused transition does, and no stored workout changes. */
internal suspend fun WorkoutRepository.assertRefused(what: String, action: suspend () -> Unit) {
  val before = all()
  assertFailsWith<IllegalStateException>("$what during another workout") { action() }
  assertEquals(before, all(), "stored workouts after a refused $what")
}

/** Room answers on its own threads, so the main looper is pumped until [done]. */
internal fun awaitOnMain(what: String, done: () -> Boolean) {
  val deadline = System.nanoTime() + WAIT_NANOS
  while (!done()) {
    check(System.nanoTime() < deadline) { "never happened: $what" }
    pumpMain()
  }
}

/** Leaves time for a late event that must not come. */
internal fun settleOnMain() {
  val deadline = System.nanoTime() + SETTLE_NANOS
  while (System.nanoTime() < deadline) pumpMain()
}

/** Runs what is due, then waits for the next message, but not longer than one poll. */
private fun pumpMain() {
  val looper = Shadow.extract<ShadowPausedLooper>(Looper.getMainLooper())
  looper.idle()
  looper.poll(POLL_MS)
}

/** Stores the second plan as the real generator does, once [gate] is open. */
internal class StoringGenerator(
  private val workouts: WorkoutRepository,
  private val gate: CompletableDeferred<Unit> = CompletableDeferred(Unit),
) : WorkoutGenerator {
  var requests = 0
    private set

  override suspend fun checkinOptions(): CheckinOptions =
    CheckinOptions(
      places =
        listOf(
          Place(
            id = RULE_PLACE,
            name = "Park",
            type = PlaceType.Outdoors,
            inventory =
              mapOf(EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available),
          ),
        ),
    )

  override suspend fun generate(checkin: Checkin?): GenerationOutcome {
    requests++
    gate.await()
    return GenerationOutcome.Generated(workouts.generateForRule(RULE_SECOND, minute = 1))
  }
}
