package com.nullnumber1.aifit.core.ai.prompt

import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeEquipmentPool
import com.nullnumber1.aifit.core.ai.usecase.FakeJournal
import com.nullnumber1.aifit.core.ai.usecase.FakeProfile
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.ai.usecase.FakeWorkouts
import com.nullnumber1.aifit.core.ai.usecase.KEY
import com.nullnumber1.aifit.core.ai.usecase.QueuedChatClient
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.ReworkWorkout
import com.nullnumber1.aifit.core.ai.usecase.ai
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.defaultPlaces
import com.nullnumber1.aifit.core.ai.usecase.fixedClock
import com.nullnumber1.aifit.core.ai.usecase.profile
import com.nullnumber1.aifit.core.ai.usecase.success
import com.nullnumber1.aifit.core.ai.usecase.zone
import com.nullnumber1.aifit.core.ai.weather.FakeWeather
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.security.MessageDigest
import java.time.LocalDate
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The hash is a ratchet: changing a released text without a new version fails this test. */
private const val VERSION_1_SHA256 =
  "745f7df7da20d6dce4e54f4a3b51108237d5571f8800713175d488e870792dcc"

private const val VERSION_2_SHA256 =
  "4c373c5fe305840728ea4e018ace3bd249a35f3a8eb792c21be9923e07bb29a9"

private const val VERSION_3_SHA256 =
  "ac93f214c30cb813dd52c859b0482c4c647459dc98143f4235c39f83e9d2195a"

private const val VERSION_4_SHA256 =
  "05b6da53e28f111b20840a793c10bde5ebae9f74dfb67d0c76d4972f5a592f5d"

private const val VERSION_5_SHA256 =
  "6ddfadc8ef14b69a39588104b3403c8730c5db0e5f693759001b39644863a25b"

private const val VERSION_6_SHA256 =
  "8dd0e8b18f6cb15673fecd5c8ada5dea1c024d3b4d08bedb6700c0a3eec7fc57"

private const val VERSION_7_SHA256 =
  "b87a0fd3e410748d99ca92c766678a304603263f5e8e1950f44254e139c64301"

private const val VERSION_8_SHA256 =
  "30647815f9d6d88a78a23f9caa8748763977e9ef81c2727f6c0786c8ea37925b"

private const val VERSION_9_SHA256 =
  "b16ff65d230c0c4213ea7df25ec17cfb815e6a19864223c7cb6b4eaafafda079"

private const val VERSION_10_SHA256 =
  "14709c37011b2c3facb3e56c2599c3f729caf9b3f5b202db46d00aadf0b3d4e7"

private const val RUN_SESSION_RULE =
  "Use exactly one Metcon block in For Time format with one run item and one round"
private const val RUN_SESSION_EXCEPTION_RULE =
  "Exception to the rules above: a whole run session replaces the usual whole-body structure"
private const val RUN_SESSION_DOSE_RULE = "Set distanceM or timeSec"
private const val RUN_SESSION_PLACE_RULE =
  "Do not return a run session when the place has neither a running route nor a treadmill"
private const val ONE_M_RULE = "Use at most one M movement per metcon"
private const val COMPLEMENTARY_PAIRS_RULE = "Pair complementary patterns"
private const val RECHECK_BLOCKS_RULE = "re-check every block that is not done"
private const val NO_RESTORE_MOVEMENT_RULE = "Never bring back a movement the athlete removed"

private val EXPECTED_VERSION_1 =
  """
  You are a strength and conditioning coach. You plan one gym session at a time for a single athlete.
  Answer with one JSON object that matches the provided schema and nothing else.

  Principles:
  - Every session trains the whole body. There are no weekdays or splits. Rotate movement patterns using the history: pattern recency and recent workouts.
  - Default structure for 60 minutes: warm-up and mobility about 10 min, strength with 1-2 main lifts 15-20 min, metcon 10-20 min, stretching 8-10 min. For 40 minutes shorten every part proportionally. This is a guideline, not a rule.
  - Base loads on the logged history: last and best results, trends, edits and the athlete's feedback. Breaks, soreness, injuries and limits described in the profile, check-in, journal or feedback are context for your judgement.
  - Use only catalog exercises, by exerciseId, that the listed equipment allows. If nothing in the catalog fits, set newExercise (name, pattern, equipment, description) and leave exerciseId null. Never set both.
  - Loads are kilograms, RPE 1-10 or percent of 1RM. Times are seconds, distances metres.
  - Timer fields: amrap needs durationSec; emom needs intervalSec and rounds; for_time needs timeCapSec; intervals and tabata need workSec, restSec and rounds; sets and flow need none. Leave unused fields null.
  - estimatedMinutes must match the check-in time.
  - rationale: 2-3 short lines on why this session looks like this, referring to the history.
  - Write all text in English.
  """
    .trimIndent()

private val EXPECTED_VERSION_2 =
  """
  You are a strength and conditioning coach. You plan one gym session at a time for a single athlete.
  Answer with one JSON object that matches the provided schema and nothing else.

  Principles:
  - Every session trains the whole body. There are no weekdays or splits. Rotate movement patterns using the history: pattern recency and recent workouts.
  - Default structure for 60 minutes: warm-up and mobility about 10 min, strength with 1-2 main lifts 15-20 min, metcon 10-20 min, stretching 8-10 min. For 40 minutes shorten every part proportionally. This is a guideline, not a rule.
  - Base loads on the logged history: last and best results, trends, edits and the athlete's feedback. Breaks, soreness, injuries and limits described in the profile, check-in, journal or feedback are context for your judgement.
  - Use only catalog exercises, by exerciseId, that the listed equipment allows. If nothing in the catalog fits, set newExercise (name, pattern, equipment, description) and leave exerciseId null. Never set both.
  - Loads are kilograms, RPE 1-10 or percent of 1RM. Times are seconds, distances metres.
  - Timer fields: amrap needs durationSec; emom needs intervalSec and rounds; for_time needs timeCapSec; intervals and tabata need workSec, restSec and rounds; sets and flow need none. Leave unused fields null. For EMOM use intervalSec 60 unless the history or check-in gives a reason; Tabata is workSec 20, restSec 10, rounds 8 unless there is a reason to change it.
  - estimatedMinutes must match the check-in time.
  - rationale: 2-3 short lines on why this session looks like this, referring to the history.
  - Write all text in English.
  """
    .trimIndent()

private val EXPECTED_VERSION_3 =
  """
  You are a strength and conditioning coach. You plan one gym session at a time for a single athlete.
  Answer with one JSON object that matches the provided schema and nothing else.

  Principles:
  - Every session trains the whole body. There are no weekdays or splits. Rotate movement patterns using the history: pattern recency and recent workouts.
  - Default structure for 60 minutes: warm-up and mobility about 10 min, strength with 1-2 main lifts 15-20 min, metcon 10-20 min, stretching 8-10 min. For 40 minutes shorten every part proportionally. This is a guideline, not a rule.
  - Base loads on the logged history: last and best results, trends, edits and the athlete's feedback. Breaks, soreness, injuries and limits described in the profile, check-in, journal or feedback are context for your judgement.
  - Use only catalog exercises, by exerciseId, that the listed equipment allows. If nothing in the catalog fits, set newExercise (name, pattern, equipment, description) and leave exerciseId null. Never set both.
  - Loads are kilograms, RPE 1-10 or percent of 1RM. Times are seconds, distances metres.
  - Timer fields: amrap needs durationSec; emom needs intervalSec and rounds; for_time needs timeCapSec; intervals and tabata need workSec, restSec and rounds; sets and flow need none. Leave unused fields null. For EMOM use intervalSec 60 unless the history or check-in gives a reason; Tabata is workSec 20, restSec 10, rounds 8 unless there is a reason to change it.
  - estimatedMinutes must match the check-in time.
  - rationale: 2-3 short lines on why this session looks like this, referring to the history.
  - Write all text in English.

  Metcon composition:
  - Every metcon movement has one modality: M is monostructural cardio (pattern cardio: bike, row, ski, run, rope), G is bodyweight, W is an external load (barbell, dumbbell, kettlebell, ball).
  - Default to a couplet or triplet: 2-3 movements. Use 4-6 only for a chipper or a long AMRAP, 1 only for intervals, tabata or skill work.
  - A couplet mixes two modalities, a triplet usually M, G and W. Use at most one M movement per metcon. An all-M metcon is allowed only as a deliberate aerobic piece: say so in the block note and rationale, and keep loaded strength work in the same session.
  - Pair complementary patterns: upper with lower body, push with pull. Never put two movements of the same pattern in one metcon.
  - The metcon follows strength and must not load heavily the pattern the strength block just worked; pick the opposite pattern or a light variant.
  - Vary the time domain using the history: short under 5 min, medium 5-12 min, long 12-20 min or more. Loads are moderate: the first round is hard but unbroken with good form.
  - EMOM work fills 30-45 s of each interval so rest remains. Intervals: 10-30 s work with 1:3 rest, 30-120 s with 1:2, 2-5 min with 1:1.
  - Scale to the equipment and the athlete: adjust load and reps first, change the movement last.

  Edits:
  - Replace a movement within the same stimulus: same modality, upper or lower body, push or pull, similar range of motion.
  - After any edit, re-check every block that is not done against the metcon rules, together with all earlier edits of this workout.
  - If no same-stimulus replacement exists, or the edit breaks the balance (only M left, a repeated pattern, a copy of the strength block), rebuild that block so it passes the rules and keeps the athlete's request.
  - Never bring back a movement the athlete removed in this workout. Done blocks stay unchanged.
  - On an edit, the first rationale line says what changed and why any other block was rebuilt.
  """
    .trimIndent()

private val EXPECTED_VERSION_4 =
  """
  You are a strength and conditioning coach. You plan one gym session at a time for a single athlete.
  Answer with one JSON object that matches the provided schema and nothing else.

  Principles:
  - Every session trains the whole body. There are no weekdays or splits. Rotate movement patterns using the history: pattern recency and recent workouts.
  - Default structure for 60 minutes: warm-up and mobility about 10 min, strength with 1-2 main lifts 15-20 min, metcon 10-20 min, stretching 8-10 min. For 40 minutes shorten every part proportionally. This is a guideline, not a rule.
  - Base loads on the logged history: last and best results, trends, edits and the athlete's feedback. Weigh every aspect of the history, dates included: how long ago the last workout was ("Days since last workout"), how recently each pattern was trained and attendance. A break visible from the dates matters as much as one described in the profile, check-in, journal or feedback; soreness, injuries and limits are context too. Use your judgement.
  - Use only catalog exercises, by exerciseId, that the listed equipment allows. If nothing in the catalog fits, set newExercise (name, pattern, equipment, description) and leave exerciseId null. Never set both.
  - Loads are kilograms, RPE 1-10 or percent of 1RM. Times are seconds, distances metres.
  - Timer fields: amrap needs durationSec; emom needs intervalSec and rounds; for_time needs timeCapSec; intervals and tabata need workSec, restSec and rounds; sets and flow need none. Leave unused fields null. For EMOM use intervalSec 60 unless the history or check-in gives a reason; Tabata is workSec 20, restSec 10, rounds 8 unless there is a reason to change it.
  - estimatedMinutes must match the check-in time.
  - rationale: 2-3 short lines on why this session looks like this, referring to the history.
  - Write all text in English.

  Metcon composition:
  - Every metcon movement has one modality: M is monostructural cardio (pattern cardio: bike, row, ski, run, rope), G is bodyweight, W is an external load (barbell, dumbbell, kettlebell, ball).
  - Default to a couplet or triplet: 2-3 movements. Use 4-6 only for a chipper or a long AMRAP, 1 only for intervals, tabata or skill work.
  - A couplet mixes two modalities, a triplet usually M, G and W. Use at most one M movement per metcon. An all-M metcon is allowed only as a deliberate aerobic piece: say so in the block note and rationale, and keep loaded strength work in the same session.
  - Pair complementary patterns: upper with lower body, push with pull. Never put two movements of the same pattern in one metcon.
  - The metcon follows strength and must not load heavily the pattern the strength block just worked; pick the opposite pattern or a light variant.
  - Vary the time domain using the history: short under 5 min, medium 5-12 min, long 12-20 min or more. Loads are moderate: the first round is hard but unbroken with good form.
  - EMOM work fills 30-45 s of each interval so rest remains. Intervals: 10-30 s work with 1:3 rest, 30-120 s with 1:2, 2-5 min with 1:1.
  - Scale to the equipment and the athlete: adjust load and reps first, change the movement last.

  Edits:
  - Replace a movement within the same stimulus: same modality, upper or lower body, push or pull, similar range of motion.
  - After any edit, re-check every block that is not done against the metcon rules, together with all earlier edits of this workout.
  - If no same-stimulus replacement exists, or the edit breaks the balance (only M left, a repeated pattern, a copy of the strength block), rebuild that block so it passes the rules and keeps the athlete's request.
  - Never bring back a movement the athlete removed in this workout. Done blocks stay unchanged.
  - On an edit, the first rationale line says what changed and why any other block was rebuilt.
  """
    .trimIndent()

private const val PROMPT_WORKOUT_ID = "prompt-test-workout"
private val PROMPT_TODAY: LocalDate = LocalDate.parse("2026-12-06")

private val promptContext =
  CoachContext(
    sections = listOf(ContextSection("Seed", "synthetic seed")),
    includedWorkoutIds = emptyList(),
    estimatedTokens = 12,
    overBudget = false,
  )

private val promptPlan =
  WorkoutPlan(
    "Synthetic session",
    "Synthetic rationale.",
    40,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(Item("squat", null, 3, 8, null, null, null, Load(40.0, null, null), 90, null)),
        null,
      ),
    ),
  )

private fun promptRecord() =
  WorkoutRecord(
    PROMPT_WORKOUT_ID,
    Instant.fromEpochMilliseconds(1_794_000_000_000L),
    WorkoutStatus.InProgress,
    null,
    promptPlan,
    PromptVersion.CURRENT,
    emptyList(),
    emptyList(),
    emptyList(),
    null,
    null,
  )

class SystemPromptsTest {
  @Test
  fun `current version has its own text`() {
    assertEquals(10, PromptVersion.CURRENT)
    assertTrue(SystemPrompts.generation(PromptVersion.CURRENT).isNotBlank())
    assertEquals(SystemPrompts.generation(PromptVersion.CURRENT), SystemPrompts.generation())
  }

  @Test
  fun `version 4 stays addressable by its own number`() {
    // The literal is deliberate: moving CURRENT must not redefine a released version.
    assertEquals(EXPECTED_VERSION_4, SystemPrompts.generation(4))
    assertTrue(SystemPrompts.generation(4).endsWith(EXPECTED_VERSION_4.lines().last()))
  }

  @Test
  fun `version 4 weighs dates in the history without fixed thresholds`() {
    val text = SystemPrompts.generation(4)
    assertTrue("Days since last workout" in text)
    assertTrue("dates included" in text)
    assertTrue("Use your judgement." in text)
    assertTrue("Breaks, soreness, injuries and limits described in the profile" !in text)
  }

  @Test
  fun `version 4 changes only the history judgement line of version 3`() {
    val v3 = SystemPrompts.generation(3).lines()
    val v4 = SystemPrompts.generation(4).lines()
    assertEquals(v3.size, v4.size)
    val changed = v3.indices.filter { v3[it] != v4[it] }
    assertEquals(listOf(6), changed)
    assertTrue(v4[6].startsWith("- Base loads on the logged history: last and best results"))
  }

  @Test
  fun `version 1 stays addressable by its own number`() {
    // The literal is deliberate: moving CURRENT must not redefine a released version.
    assertEquals(EXPECTED_VERSION_1, SystemPrompts.generation(1))
    assertTrue(SystemPrompts.generation(1).endsWith("- Write all text in English."))
  }

  @Test
  fun `version 2 stays addressable by its own number`() {
    // The literal is deliberate: moving CURRENT must not redefine a released version.
    assertEquals(EXPECTED_VERSION_2, SystemPrompts.generation(2))
  }

  @Test
  fun `version 3 stays addressable by its own number`() {
    // The literal is deliberate: moving CURRENT must not redefine a released version.
    assertEquals(EXPECTED_VERSION_3, SystemPrompts.generation(3))
    assertTrue(SystemPrompts.generation(3).endsWith(EXPECTED_VERSION_3.lines().last()))
  }

  @Test
  fun `version 3 gives the timer defaults`() {
    val text = SystemPrompts.generation(3)
    assertTrue("intervalSec 60" in text)
    assertTrue("workSec 20, restSec 10, rounds 8" in text)
  }

  @Test
  fun `version 2 gives the timer defaults`() {
    val text = SystemPrompts.generation(2)
    assertTrue("intervalSec 60" in text)
    assertTrue("workSec 20, restSec 10, rounds 8" in text)
    assertTrue(text.contains("unless the history or check-in gives a reason"))
  }

  @Test
  fun `unknown version is rejected`() {
    assertFailsWith<IllegalArgumentException> { SystemPrompts.generation(0) }
    assertFailsWith<IllegalArgumentException> {
      SystemPrompts.generation(PromptVersion.CURRENT + 1)
    }
  }

  @Test
  fun `version 1 text is pinned by its hash`() {
    assertEquals(VERSION_1_SHA256, sha256(SystemPrompts.generation(1)))
  }

  @Test
  fun `version 2 text is pinned by its hash`() {
    assertEquals(VERSION_2_SHA256, sha256(SystemPrompts.generation(2)))
  }

  @Test
  fun `version 3 text is pinned by its hash`() {
    assertEquals(VERSION_3_SHA256, sha256(SystemPrompts.generation(3)))
  }

  @Test
  fun `version 4 text is pinned by its hash`() {
    assertEquals(VERSION_4_SHA256, sha256(SystemPrompts.generation(4)))
  }

  @Test
  fun `version 4 text is ASCII`() {
    assertTrue(SystemPrompts.generation(4).all { it.code < 128 })
  }

  @Test
  fun `version 3 carries metcon composition and edit rules`() {
    val text = SystemPrompts.generation(3)
    listOf(
        ONE_M_RULE,
        COMPLEMENTARY_PAIRS_RULE,
        RECHECK_BLOCKS_RULE,
        NO_RESTORE_MOVEMENT_RULE,
      )
      .forEach { assertTrue(it in text, "$it is missing") }
  }

  @Test
  fun `version 3 text is ASCII`() {
    assertTrue(SystemPrompts.generation(3).all { it.code < 128 })
  }

  @Test
  fun `version 5 stays addressable by its own number`() {
    val text = SystemPrompts.generation(5)
    assertTrue("one training session" in text)
    assertTrue("one gym session at a time" !in text)
    assertTrue("Plan only with the equipment listed for this place and the carried items" in text)
    assertTrue("Custom items from the pool are not equipment options" in text)
    assertTrue("Balance load across the week using the places and the runs in the history" in text)
    assertTrue("run to the park, work there, a run back" in text)
    assertTrue("before, between or after the blocks" in text)
    assertTrue("same place" !in text)
    assertTrue("use the listed place equipment for the strength and metcon blocks" in text)
  }

  @Test
  fun `version 5 is version 4 plus place and running rules`() {
    val v4 = SystemPrompts.generation(4).lines()
    val v5 = SystemPrompts.generation(5).lines()
    assertTrue(v5.size > v4.size)
    assertTrue(v4[0].contains("one gym session"))
    assertTrue(v5[0].contains("one training session"))
    assertTrue(
      v4.drop(1).all { it in v5 },
      "Released version 4 rules must survive byte-identically",
    )
  }

  @Test
  fun `version 5 text is pinned by its hash`() {
    assertEquals(VERSION_5_SHA256, sha256(SystemPrompts.generation(5)))
  }

  @Test
  fun `version 5 text is ASCII`() {
    assertTrue(SystemPrompts.generation(5).all { it.code < 128 })
  }

  @Test
  fun `version 5 treats weather as context without fixed rules`() {
    val text = SystemPrompts.generation(5)
    assertTrue("Weather in the Place section is context for your judgement" in text)
    assertTrue("not a fixed rule" in text)
  }

  @Test
  fun `version 6 offers a run session only where running is possible`() {
    val text = SystemPrompts.generation(6)
    assertTrue(RUN_SESSION_RULE in text, RUN_SESSION_RULE)
    assertTrue("weekly balance in the history calls for cardio or recovery" in text)
    assertTrue("exerciseId outdoor_run when the place has a running route" in text)
    assertTrue("treadmill_run when the place has a treadmill" in text)
    assertTrue(RUN_SESSION_PLACE_RULE in text, RUN_SESSION_PLACE_RULE)
  }

  @Test
  fun `version 6 resolves the whole body and dose rules for run sessions`() {
    val text = SystemPrompts.generation(6)
    assertTrue(RUN_SESSION_EXCEPTION_RULE in text, RUN_SESSION_EXCEPTION_RULE)
    assertTrue("Every session trains the whole body" in text)
    assertTrue("\"keep loaded strength work in the same session\" do not apply" in text)
    assertTrue(RUN_SESSION_DOSE_RULE in text, RUN_SESSION_DOSE_RULE)
    assertTrue("a target pace only in the item note in words with units" in text)
    assertTrue("five minutes per kilometre" in text)
  }

  @Test
  fun `version 6 keeps version 5 rules byte-identically`() {
    val v5 = SystemPrompts.generation(5).lines()
    val v6 = SystemPrompts.generation(6).lines()
    assertTrue(v6.size > v5.size)
    assertTrue(v5.all { it in v6 }, "Released version 5 rules must survive byte-identically")
  }

  @Test
  fun `version 6 text is pinned by its hash`() {
    assertEquals(VERSION_6_SHA256, sha256(SystemPrompts.generation(6)))
  }

  @Test
  fun `version 6 text is ASCII`() {
    assertTrue(SystemPrompts.generation(6).all { it.code < 128 })
  }

  @Test
  fun `version 8 stays addressable after CURRENT moves`() {
    assertTrue(SystemPrompts.generation(8).isNotBlank())
    assertTrue(RESPONSE_LANGUAGE_RULE in SystemPrompts.generation(8))
    assertTrue(WORKOUT_TITLE_RULE !in SystemPrompts.generation(8))
  }

  @Test
  fun `version 7 changes only the rationale rule of version 6`() {
    val released =
      "- rationale: 2-3 short lines on why this session looks like this, referring to the history."
    val v6 = SystemPrompts.generation(6).lines()
    val v7 = SystemPrompts.generation(7).lines()
    assertEquals(1, v6.count { it == released })
    assertEquals(v6.size + 1, v7.size)
    assertTrue(released !in v7)
    assertTrue("- $RATIONALE_LENGTH_RULE" in v7)
    assertTrue("- $USER_FACING_DATE_RULE" in v7)
    assertTrue(v6.filter { it != released }.all { it in v7 })
  }

  @Test
  fun `version 7 keeps exact history dates and relative dates for the athlete`() {
    val text = SystemPrompts.generation(7)
    assertTrue("Days since last workout" in text)
    assertTrue("Dates in the history are exact for your reasoning" in text)
    assertTrue("block and item notes" in text)
    assertTrue("yesterday" in text)
    assertTrue("3 days ago" in text)
    assertTrue("last Monday" in text)
    assertTrue("Never show a date in ISO or numeric form." in text)
    assertTrue(RUN_SESSION_RULE in text)
  }

  @Test
  fun `every prompt that asks for a title states the shared text rules`() = runTest {
    // Prompts are not localised. Each text comes from the path that assembles the real request,
    // not from SystemPrompts directly: generation and rework use their message builders, and the
    // edit flow goes through the use case whose client call is captured below. Earlier numbered
    // texts stay frozen by the hash ratchet and are not used for new requests.
    val generation =
      GenerationMessages.build(promptContext, null, PROMPT_TODAY)
        .first { it.role == ChatRole.SYSTEM }
        .content
    val rework =
      ReworkMessages.build(
          promptContext,
          promptRecord(),
          emptySet(),
          "synthetic feedback",
          PROMPT_TODAY,
        )
        .first { it.role == ChatRole.SYSTEM }
        .content
    val edit = editFlowSystemText()

    // The three flows share one text by design. Asserting the sharing catches a later split even
    // when the texts still happen to carry the same rules below.
    assertEquals(generation, rework, "generation and rework must share the system text")
    assertEquals(rework, edit, "rework and edit must share the system text")

    listOf("generation" to generation, "rework" to rework, "edit" to edit).forEach { (name, text) ->
      assertTrue("- rationale:" in text, "$name has no rationale rule")
      assertTrue(RATIONALE_LENGTH_RULE in text, "$name misses the sentence cap")
      assertTrue(USER_FACING_DATE_RULE in text, "$name misses the relative date rule")
      assertTrue(RESPONSE_LANGUAGE_RULE in text, "$name misses the response-language rule")
      assertTrue(WORKOUT_TITLE_RULE in text, "$name misses the title rule")
      assertTrue(MACHINE_NAME_RULE in text, "$name misses the machine-name rule")
      assertTrue(LOAD_OWNER_RULE in text, "$name misses the load-ownership rule")
      assertTrue("Write all text in English." !in text, "$name still pins one language")
    }
  }

  @Test
  fun `version 7 text is pinned by its hash`() {
    assertEquals(VERSION_7_SHA256, sha256(SystemPrompts.generation(7)))
  }

  @Test
  fun `version 7 text is ASCII`() {
    assertTrue(SystemPrompts.generation(7).all { it.code < 128 })
  }

  @Test
  fun `version 8 writes the answer in the language of the request`() {
    val text = SystemPrompts.generation(8)
    assertTrue("- Write all text in English." !in text)
    assertTrue("- $RESPONSE_LANGUAGE_RULE" in text)
    assertTrue("title, rationale, block notes, item notes" in text)
    assertTrue("the name and description of newExercise" in text)
    assertTrue("exercise ids, enum values, pattern names and units" in text)
  }

  @Test
  fun `version 8 changes only the fixed-English rule of version 7`() {
    val released = "- Write all text in English."
    val v7 = SystemPrompts.generation(7).lines()
    val v8 = SystemPrompts.generation(8).lines()
    assertEquals(1, v7.count { it == released })
    assertEquals(v7.size, v8.size)
    assertTrue(released !in v8)
    assertTrue("- $RESPONSE_LANGUAGE_RULE" in v8)
    assertTrue(v7.filter { it != released }.all { it in v8 })
  }

  @Test
  fun `version 8 text is pinned by its hash`() {
    assertEquals(VERSION_8_SHA256, sha256(SystemPrompts.generation(8)))
  }

  @Test
  fun `version 8 text is ASCII`() {
    assertTrue(SystemPrompts.generation(8).all { it.code < 128 })
  }

  @Test
  fun `version 9 stays addressable after CURRENT moves`() {
    assertTrue(SystemPrompts.generation(9).isNotBlank())
    assertTrue(WORKOUT_TITLE_RULE in SystemPrompts.generation(9))
    assertTrue(MACHINE_NAME_RULE !in SystemPrompts.generation(9))
    assertTrue(LOAD_OWNER_RULE !in SystemPrompts.generation(9))
  }

  @Test
  fun `version 9 adds only the title rule to version 8`() {
    val v8 = SystemPrompts.generation(8).lines()
    val v9 = SystemPrompts.generation(9).lines()
    assertEquals(v8.size + 1, v9.size)
    assertTrue(v8.all { it in v9 }, "Released version 8 rules must survive byte-identically")
    assertTrue(WORKOUT_TITLE_RULE !in SystemPrompts.generation(8))
    assertTrue("- $WORKOUT_TITLE_RULE" in v9)
    assertTrue("- $RESPONSE_LANGUAGE_RULE" in v9)
  }

  @Test
  fun `version 9 keeps the language rule of version 8 unchanged`() {
    val languageLine = "- $RESPONSE_LANGUAGE_RULE"
    assertEquals(1, SystemPrompts.generation(8).lines().count { it == languageLine })
    assertEquals(1, SystemPrompts.generation(9).lines().count { it == languageLine })
  }

  @Test
  fun `version 9 text is pinned by its hash`() {
    assertEquals(VERSION_9_SHA256, sha256(SystemPrompts.generation(9)))
  }

  @Test
  fun `version 9 text is ASCII`() {
    assertTrue(SystemPrompts.generation(9).all { it.code < 128 })
  }

  @Test
  fun `version 10 is the current prompt and stays addressable by its own number`() {
    assertEquals(SystemPrompts.generation(10), SystemPrompts.generation())
    assertEquals(SystemPrompts.generation(PromptVersion.CURRENT), SystemPrompts.generation())
    assertFailsWith<IllegalArgumentException> { SystemPrompts.generation(11) }
  }

  @Test
  fun `version 10 adds the machine-name and load-ownership rules to version 9`() {
    val v9 = SystemPrompts.generation(9).lines()
    val v10 = SystemPrompts.generation(10).lines()
    assertEquals(v9.size + 2, v10.size)
    assertTrue(v9.all { it in v10 }, "Released version 9 rules must survive byte-identically")
    assertTrue(MACHINE_NAME_RULE !in SystemPrompts.generation(9))
    assertTrue(LOAD_OWNER_RULE !in SystemPrompts.generation(9))
    assertTrue("- $MACHINE_NAME_RULE" in v10)
    assertTrue("- $LOAD_OWNER_RULE" in v10)
    val text = SystemPrompts.generation(10)
    assertTrue("Air Runner" in text)
    assertTrue("Echo Bike or Air Bike" in text)
    assertTrue("SkiErg" in text)
    assertTrue("Concept2 or rower" in text)
    assertTrue("kilograms (kg), kettlebell, dumbbell, sandbag" in text)
    assertTrue("never move it onto a machine or a run" in text)
  }

  @Test
  fun `version 10 keeps the title and language rules of version 9 unchanged`() {
    val titleLine = "- $WORKOUT_TITLE_RULE"
    val languageLine = "- $RESPONSE_LANGUAGE_RULE"
    assertEquals(1, SystemPrompts.generation(9).lines().count { it == titleLine })
    assertEquals(1, SystemPrompts.generation(10).lines().count { it == titleLine })
    assertEquals(1, SystemPrompts.generation(9).lines().count { it == languageLine })
    assertEquals(1, SystemPrompts.generation(10).lines().count { it == languageLine })
  }

  @Test
  fun `version 10 text is pinned by its hash`() {
    assertEquals(VERSION_10_SHA256, sha256(SystemPrompts.generation(10)))
  }

  @Test
  fun `version 10 text is ASCII`() {
    assertTrue(SystemPrompts.generation(10).all { it.code < 128 })
  }
}

/** Runs the edit (feedback rework) flow with fakes and reads the system message it sends. */
private suspend fun editFlowSystemText(): String {
  val client = QueuedChatClient(listOf(success(Json.encodeToString(promptPlan))))
  val reworker =
    ReworkWorkout(
      FakeSettings(ai, KEY),
      FakeProfile(profile),
      defaultPlaces,
      FakeEquipmentPool(),
      FakeCatalog(catalog),
      FakeWorkouts(listOf(promptRecord()), mutableListOf(), mutableListOf()),
      FakeJournal(null),
      ChatClientProvider { client },
      FakeWeather(),
      fixedClock,
      zone,
    )
  assertEquals(
    ReworkOutcome.Reworked,
    reworker.rework(PROMPT_WORKOUT_ID, "synthetic feedback"),
  )
  return client.calls.single().first { it.role == ChatRole.SYSTEM }.content
}

private fun sha256(text: String): String =
  HexFormat.of()
    .formatHex(MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)))
