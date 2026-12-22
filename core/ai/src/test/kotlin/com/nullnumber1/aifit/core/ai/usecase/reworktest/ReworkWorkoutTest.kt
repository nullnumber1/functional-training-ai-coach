package com.nullnumber1.aifit.core.ai.usecase.reworktest

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.ContextSection
import com.nullnumber1.aifit.core.ai.prompt.METCON_REBUILD_RULE
import com.nullnumber1.aifit.core.ai.prompt.NO_RESTORE_RULE
import com.nullnumber1.aifit.core.ai.prompt.PromptVersion
import com.nullnumber1.aifit.core.ai.prompt.REWORK_INSTRUCTION
import com.nullnumber1.aifit.core.ai.prompt.ReworkMessages
import com.nullnumber1.aifit.core.ai.prompt.SystemPrompts
import com.nullnumber1.aifit.core.ai.prompt.TIME_BUDGET_RULE
import com.nullnumber1.aifit.core.ai.prompt.USER_FACING_DATE_RULE
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeEquipmentPool
import com.nullnumber1.aifit.core.ai.usecase.FakeJournal
import com.nullnumber1.aifit.core.ai.usecase.FakePlaces
import com.nullnumber1.aifit.core.ai.usecase.FakeProfile
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.ai.usecase.FakeWorkouts
import com.nullnumber1.aifit.core.ai.usecase.KEY
import com.nullnumber1.aifit.core.ai.usecase.QueuedChatClient
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.ReworkWorkout
import com.nullnumber1.aifit.core.ai.usecase.STALE_RECORD_ERROR
import com.nullnumber1.aifit.core.ai.usecase.Saved
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.ai.usecase.ai
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.checkin
import com.nullnumber1.aifit.core.ai.usecase.defaultPlaces
import com.nullnumber1.aifit.core.ai.usecase.fixedClock
import com.nullnumber1.aifit.core.ai.usecase.inventory
import com.nullnumber1.aifit.core.ai.usecase.lockedBlocksError
import com.nullnumber1.aifit.core.ai.usecase.placeWith
import com.nullnumber1.aifit.core.ai.usecase.profile
import com.nullnumber1.aifit.core.ai.usecase.sseChatClient
import com.nullnumber1.aifit.core.ai.usecase.success
import com.nullnumber1.aifit.core.ai.usecase.zone
import com.nullnumber1.aifit.core.ai.weather.FakeWeather
import com.nullnumber1.aifit.core.ai.weather.sampleForecast
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal const val ID = "w1"
private val TODAY: LocalDate = LocalDate.parse("2026-12-06")

private val noTimer = TimerSpec(null, null, null, null, null, null)

private fun repItem(reps: Int, sets: Int? = null) =
  Item("squat", null, sets, reps, null, null, null, Load(40.0, null, null), 90, null)

internal fun block(kind: BlockKind, format: BlockFormat, note: String? = null, reps: Int = 8) =
  Block(
    kind,
    format,
    if (format == BlockFormat.Amrap) TimerSpec(300, null, null, null, null, null) else noTimer,
    listOf(repItem(reps, if (format == BlockFormat.Sets) 3 else null)),
    note,
  )

internal fun samplePlan(title: String = "Synthetic session", minutes: Int = 40) =
  WorkoutPlan(
    title,
    "Synthetic rationale.",
    minutes,
    listOf(
      block(BlockKind.Mobility, BlockFormat.Flow),
      block(BlockKind.Strength, BlockFormat.Sets),
      block(BlockKind.Metcon, BlockFormat.Amrap),
    ),
  )

internal fun stored(
  plan: WorkoutPlan = samplePlan(),
  status: WorkoutStatus = WorkoutStatus.InProgress,
  recordCheckin: Checkin? = checkin,
  completed: Set<Int> = emptySet(),
  logs: List<SetLog> = emptyList(),
  metcons: List<MetconResult> = emptyList(),
) =
  WorkoutRecord(
    ID,
    Instant.fromEpochMilliseconds(1_794_000_000_000L),
    status,
    recordCheckin,
    plan,
    1,
    emptyList(),
    logs,
    metcons,
    Feedback(6, "ok", emptyMap()).takeIf { status == WorkoutStatus.Completed },
    Instant.fromEpochMilliseconds(1_794_000_060_000L).takeIf { status == WorkoutStatus.Completed },
    completed,
  )

internal fun planJson(plan: WorkoutPlan = samplePlan()) = Json.encodeToString(plan)

internal fun answer(json: String = planJson()) = success(json)

private val reworkContext =
  CoachContext(
    sections = listOf(ContextSection("Seed", "synthetic seed")),
    includedWorkoutIds = emptyList(),
    estimatedTokens = 12,
    overBudget = false,
  )

internal class Env(
  record: WorkoutRecord? = stored(),
  settings: AiSettings = ai,
  key: String? = KEY,
  athlete: Profile? = profile,
  answers: List<AiResult<ChatCompletion>> = listOf(answer()),
  exercises: List<Exercise> = catalog,
  statuses: Map<Equipment, EquipmentStatus> = inventory,
  places: FakePlaces = FakePlaces(listOf(placeWith(statuses))),
  /** What the repository returns once the model has been asked: a fact recorded meanwhile. */
  raced: WorkoutRecord? = record,
  weather: FakeWeather = FakeWeather(),
) {
  val client = QueuedChatClient(answers)
  val edits = mutableListOf<Pair<String, Edit>>()
  private val base = FakeWorkouts(listOfNotNull(record), mutableListOf<Saved>(), edits)
  val workouts =
    object : WorkoutRepository by base {
      override suspend fun get(id: String): WorkoutRecord? =
        if (client.calls.isEmpty()) base.get(id) else raced?.takeIf { it.id == id }
    }
  val reworker =
    ReworkWorkout(
      FakeSettings(settings, key),
      FakeProfile(athlete),
      places,
      FakeEquipmentPool(),
      FakeCatalog(exercises),
      workouts,
      FakeJournal(null),
      ChatClientProvider { client },
      weather,
      fixedClock,
      zone,
    )

  fun userMessage(): String = client.calls.first().last { it.role == ChatRole.USER }.content

  /** The repair text sent before call [call] (1-based index of a retry). */
  fun repairText(call: Int): String = client.calls[call].last { it.role == ChatRole.USER }.content
}

internal fun WorkoutPlan.withBlocks(vararg blocks: Block) = copy(blocks = blocks.toList())

/** Two strength blocks of the same kind and format, told apart only by their content. */
private fun sameKindPlan() =
  samplePlan()
    .withBlocks(
      block(BlockKind.Mobility, BlockFormat.Flow),
      block(BlockKind.Strength, BlockFormat.Sets, reps = 5),
      block(BlockKind.Strength, BlockFormat.Sets, reps = 8),
      block(BlockKind.Metcon, BlockFormat.Amrap),
    )

/** Two edits stored in reverse time order: an AI feedback edit and a later manual one. */
private fun recordWithTwoEdits(): WorkoutRecord {
  val before =
    samplePlan()
      .withBlocks(
        block(BlockKind.Mobility, BlockFormat.Flow),
        block(BlockKind.Strength, BlockFormat.Sets)
          .copy(items = listOf(repItem(8).copy(exerciseId = "farmer-carry"))),
        block(BlockKind.Metcon, BlockFormat.Amrap),
      )
  val afterFeedback =
    before.withBlocks(
      before.blocks[0],
      before.blocks[1].copy(items = listOf(repItem(8).copy(exerciseId = "sandbag"))),
      before.blocks[2],
    )
  val afterManual = afterFeedback.copy(title = "Owner title")
  return stored(plan = afterManual)
    .copy(
      edits =
        listOf(
          Edit(
            Instant.parse("2026-12-05T21:00:00Z"),
            EditSource.Manual,
            null,
            afterFeedback,
            afterManual,
          ),
          Edit(
            Instant.parse("2026-12-05T20:00:00Z"),
            EditSource.AiFeedback,
            "replace farmer carry",
            before,
            afterFeedback,
          ),
        ),
    )
}

private fun assertRejectedAfterBudget(env: Env, outcome: ReworkOutcome, locked: Set<Int>) {
  assertTrue(outcome is ReworkOutcome.Failed, "$outcome")
  assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
  assertEquals(listOf(lockedBlocksError(locked)), outcome.errors)
  assertEquals(3, env.client.calls.size)
  assertTrue(env.edits.isEmpty())
}

class ReworkWorkoutTest {
  @Test
  fun `successful rework saves a trimmed AiFeedback edit`() = runTest {
    val original = samplePlan()
    val env = Env(answers = listOf(answer(planJson(samplePlan("Reworked")))))
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "  less pressing  "))
    val (id, edit) = env.edits.single()
    assertEquals(ID, id)
    assertEquals(EditSource.AiFeedback, edit.source)
    assertEquals("less pressing", edit.feedbackText)
    assertEquals(original, edit.before)
    assertEquals(samplePlan("Reworked"), edit.after)
    assertEquals(Instant.fromEpochMilliseconds(fixedClock.millis()), edit.at)
    assertEquals(1, env.client.calls.size)
  }

  @Test
  fun `rework uses the partner flag stored with the workout`() = runTest {
    val original = samplePlan()
    val reworked =
      original.copy(
        blocks =
          original.blocks.mapIndexed { index, block ->
            if (index == 1) {
              block.copy(items = block.items.map { it.copy(exerciseId = "Lying_Hamstring") })
            } else {
              block
            }
          },
      )
    val exercises =
      listOf(
        Exercise(ExerciseId("squat"), "Squat", MovementPattern.Squat, listOf(Equipment.Barbell)),
        Exercise(
          ExerciseId("Lying_Hamstring"),
          "Lying Hamstring",
          MovementPattern.Hinge,
          listOf(Equipment.Barbell),
          requiresPartner = true,
        ),
      )

    val withPartner =
      Env(
        record = stored(recordCheckin = checkin.copy(withPartner = true)),
        exercises = exercises,
        answers = listOf(answer(planJson(reworked))),
      )
    assertEquals(ReworkOutcome.Reworked, withPartner.reworker.rework(ID, "use a partner lift"))
    assertTrue("Lying_Hamstring" in withPartner.userMessage())
    assertEquals(
      "Lying_Hamstring",
      withPartner.edits.single().second.after.blocks[1].items.single().exerciseId,
    )

    // The same answer is rejected without the stored flag and repaired on the retry.
    val solo =
      Env(
        record = stored(recordCheckin = checkin),
        exercises = exercises,
        answers = listOf(answer(planJson(reworked)), answer(planJson(original))),
      )
    assertEquals(ReworkOutcome.Reworked, solo.reworker.rework(ID, "use a partner lift"))
    assertEquals(2, solo.client.calls.size)
    assertFalse("Lying_Hamstring" in solo.userMessage())
  }

  @Test
  fun `a changed completed block is retried with the error and not restored silently`() = runTest {
    val original = samplePlan()
    val changed =
      original.withBlocks(
        original.blocks[0].copy(note = "edited"),
        original.blocks[1].copy(items = listOf(original.blocks[1].items[0].copy(reps = 2))),
        original.blocks[2],
      )
    val fixed = changed.withBlocks(changed.blocks[0], original.blocks[1], original.blocks[2])
    val env =
      Env(
        record = stored(plan = original, completed = setOf(1)),
        answers = listOf(answer(planJson(changed)), answer(planJson(fixed))),
      )
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "lighter"))
    assertEquals(2, env.client.calls.size)
    val retry = env.client.calls[1]
    assertTrue(retry.any { it.role == ChatRole.ASSISTANT && it.content == planJson(changed) })
    assertTrue(lockedBlocksError(setOf(1)) in env.repairText(1), env.repairText(1))
    assertEquals(fixed, env.edits.single().second.after)
  }

  @Test
  fun `a block with a logged set is locked`() = runTest {
    val original = samplePlan()
    val changed =
      original.withBlocks(
        original.blocks[0],
        original.blocks[1].copy(note = "edited"),
        original.blocks[2],
      )
    val env =
      Env(
        record = stored(plan = original, logs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true))),
        answers = List(3) { answer(planJson(changed)) },
      )
    assertRejectedAfterBudget(env, env.reworker.rework(ID, "change the metcon"), setOf(1))
  }

  @Test
  fun `a block with a metcon result is locked`() = runTest {
    val original = samplePlan()
    val changed =
      original.withBlocks(
        original.blocks[0].copy(note = "edited"),
        original.blocks[1],
        original.blocks[2].copy(note = "harder"),
      )
    val fixed = changed.withBlocks(changed.blocks[0], original.blocks[1], original.blocks[2])
    val env =
      Env(
        record = stored(plan = original, metcons = listOf(MetconResult(2, 5, 3, null, false))),
        answers = listOf(answer(planJson(changed)), answer(planJson(fixed))),
      )
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "easier warm-up"))
    assertEquals(2, env.client.calls.size)
    assertTrue(lockedBlocksError(setOf(2)) in env.repairText(1), env.repairText(1))
    assertEquals(fixed, env.edits.single().second.after)
  }

  @Test
  fun `a same-kind block inserted before a completed one is retried`() = runTest {
    val original = samplePlan()
    val inserted =
      original.withBlocks(
        original.blocks[0],
        block(BlockKind.Strength, BlockFormat.Sets, reps = 5),
        original.blocks[1],
        original.blocks[2],
      )
    val fixed = original.withBlocks(original.blocks[0], original.blocks[1], inserted.blocks[1])
    val env =
      Env(
        record = stored(plan = original, completed = setOf(1)),
        answers = listOf(answer(planJson(inserted)), answer(planJson(fixed))),
      )
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "more strength"))
    assertEquals(2, env.client.calls.size)
    assertTrue(lockedBlocksError(setOf(1)) in env.repairText(1), env.repairText(1))
    assertEquals(fixed, env.edits.single().second.after)
  }

  @Test
  fun `swapping two same-kind blocks one of which is locked is rejected`() = runTest {
    val original = sameKindPlan()
    val swapped =
      original.withBlocks(
        original.blocks[0],
        original.blocks[2],
        original.blocks[1],
        original.blocks[3],
      )
    val env =
      Env(
        record = stored(plan = original, logs = listOf(SetLog(2, 0, 0, 40.0, 8, null, true))),
        answers = List(3) { answer(planJson(swapped)) },
      )
    assertRejectedAfterBudget(env, env.reworker.rework(ID, "heavier first"), setOf(2))
  }

  @Test
  fun `a plan missing a locked block fails after three requests without an edit`() = runTest {
    val shorter = samplePlan().copy(blocks = samplePlan().blocks.take(2))
    val env =
      Env(record = stored(completed = setOf(2)), answers = List(3) { answer(planJson(shorter)) })
    assertRejectedAfterBudget(env, env.reworker.rework(ID, "shorter"), setOf(2))
  }

  @Test
  fun `parse and locked-block errors share one budget of three requests`() = runTest {
    val original = samplePlan()
    val shifted =
      original.withBlocks(
        original.blocks[0],
        block(BlockKind.Warmup, BlockFormat.Flow, note = "extra"),
        original.blocks[1],
        original.blocks[2],
      )
    val env =
      Env(
        record = stored(plan = original, completed = setOf(1)),
        answers =
          listOf(
            answer("not json"),
            answer(planJson(shifted)),
            answer(planJson(shifted)),
            answer(planJson(samplePlan("Too late"))),
          ),
      )
    assertRejectedAfterBudget(env, env.reworker.rework(ID, "add a warm-up"), setOf(1))
  }

  @Test
  fun `a trailing unlocked block may be removed`() = runTest {
    val original = samplePlan()
    val shorter = original.withBlocks(original.blocks[0], original.blocks[1].copy(note = "edited"))
    val env =
      Env(
        record = stored(plan = original, completed = setOf(0)),
        answers = listOf(answer(planJson(shorter))),
      )

    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "drop the last block"))

    assertEquals(shorter, env.edits.single().second.after)
    assertEquals(1, env.client.calls.size)
  }

  @Test
  fun `a set logged in a changed block while the model answered is not overwritten`() = runTest {
    val original = samplePlan()
    val reworked =
      original.withBlocks(
        original.blocks[0],
        original.blocks[1].copy(note = "edited"),
        original.blocks[2],
      )
    val before = stored(plan = original)
    val env =
      Env(
        record = before,
        answers = listOf(answer(planJson(reworked))),
        raced = before.copy(setLogs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true))),
      )
    assertEquals(
      ReworkOutcome.Failed(AiFailureKind.InvalidAnswer, listOf(STALE_RECORD_ERROR)),
      env.reworker.rework(ID, "lighter strength"),
    )
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `a fact recorded in an untouched block while the model answered still saves`() = runTest {
    val original = samplePlan()
    val reworked =
      original.withBlocks(
        original.blocks[0],
        original.blocks[1],
        original.blocks[2].copy(note = "harder"),
      )
    val before = stored(plan = original)
    val env =
      Env(
        record = before,
        answers = listOf(answer(planJson(reworked))),
        raced = before.copy(completedBlocks = setOf(0)),
      )
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "harder metcon"))
    assertEquals(reworked, env.edits.single().second.after)
  }

  @Test
  fun `a plan or status changed while the model answered is not overwritten`() = runTest {
    val before = stored()
    listOf(
        before.copy(plan = samplePlan("Edited by hand")),
        before.copy(status = WorkoutStatus.Cancelled),
        null,
      )
      .forEach { raced ->
        val env =
          Env(record = before, answers = listOf(answer(planJson(samplePlan("R")))), raced = raced)
        assertEquals(
          ReworkOutcome.Failed(AiFailureKind.InvalidAnswer, listOf(STALE_RECORD_ERROR)),
          env.reworker.rework(ID, "anything"),
        )
        assertTrue(env.edits.isEmpty())
      }
  }

  @Test
  fun `all blocks locked means nothing to rework`() = runTest {
    val env = Env(record = stored(completed = setOf(0, 1, 2)))
    assertEquals(ReworkOutcome.NothingToRework, env.reworker.rework(ID, "anything"))
    assertTrue(env.client.calls.isEmpty())
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `incomplete configuration does not call the client`() = runTest {
    listOf(
        Env(key = null),
        Env(key = " "),
        Env(settings = ai.copy(baseUrl = " ")),
        Env(settings = ai.copy(model = "")),
        Env(athlete = null),
      )
      .forEach { env ->
        assertEquals(ReworkOutcome.NotConfigured, env.reworker.rework(ID, "feedback"))
        assertTrue(env.client.calls.isEmpty())
        assertTrue(env.edits.isEmpty())
      }
  }

  @Test
  fun `an empty catalog fails before a rework request is sent`() = runTest {
    val env = Env(exercises = emptyList(), answers = List(3) { answer() })

    val outcome = env.reworker.rework(ID, "feedback")

    assertTrue(outcome is ReworkOutcome.Failed, "$outcome")
    assertEquals("CatalogUnavailable", outcome.kind.name)
    assertTrue(outcome.errors.any { "exercise" in it }, "${outcome.errors}")
    assertTrue(env.client.calls.isEmpty())
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `a client network error becomes an Offline failure`() = runTest {
    val env = Env(answers = listOf(AiResult.Failure(AiError.Network("offline"))))
    assertEquals(
      ReworkOutcome.Failed(AiFailureKind.Offline, emptyList()),
      env.reworker.rework(ID, "feedback"),
    )
    assertEquals(1, env.client.calls.size)
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `user message carries the plan the locked indices and the feedback`() = runTest {
    val env =
      Env(
        record = stored(completed = setOf(0, 2)),
        answers = listOf(answer(planJson(samplePlan("Reworked")))),
      )
    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "shoulder hurts"))
    val user = env.userMessage()
    assertTrue("## Current workout\n${planJson()}\n" in user, user)
    assertTrue("## Completed blocks\nBlocks 0, 2 are done." in user, user)
    assertTrue("## Feedback\nshoulder hurts\n" in user, user)
    assertTrue("synthetic seed" in user)
    assertTrue("synthetic note" in user)
    assertTrue("2026-12-06" in user)
  }

  @Test
  fun `missing record wrong status and blank feedback are rejected`() = runTest {
    assertFailsWith<IllegalArgumentException> { Env(record = null).reworker.rework(ID, "feedback") }
    assertFailsWith<IllegalArgumentException> {
      Env(record = stored(status = WorkoutStatus.Completed)).reworker.rework(ID, "feedback")
    }
    assertFailsWith<IllegalArgumentException> { Env().reworker.rework(ID, "   ") }
  }

  @Test
  fun `a rework without a checkin uses the plan minutes as the duration budget`() = runTest {
    val record = stored(recordCheckin = null, plan = samplePlan(minutes = 40))
    val tooLong = samplePlan(title = "Too long", minutes = 60)
    val env = Env(record = record, answers = List(3) { answer(planJson(tooLong)) })

    val outcome = env.reworker.rework(ID, "make the metcon harder")

    assertTrue(outcome is ReworkOutcome.Failed, "$outcome")
    assertTrue(outcome.errors.any { "target 40" in it }, outcome.errors.toString())
    assertEquals(3, env.client.calls.size)
    assertTrue(env.edits.isEmpty())
  }

  @Test
  fun `a rework with a checkin uses the checkin minutes as the duration budget`() = runTest {
    val record = stored(recordCheckin = checkin.copy(minutes = 60))
    val withinBudget = samplePlan(title = "Reworked", minutes = 60)
    val env = Env(record = record, answers = listOf(answer(planJson(withinBudget))))

    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "make the metcon harder"))
    assertEquals(withinBudget, env.edits.single().second.after)
    assertEquals(1, env.client.calls.size)
  }

  @Test
  fun `messages use the generation system prompt and render rework sections`() {
    val messages =
      ReworkMessages.build(
        reworkContext,
        stored(completed = setOf(0)),
        setOf(0),
        "shoulder hurts",
        TODAY,
      )
    assertEquals(2, messages.size)
    assertEquals(ChatRole.SYSTEM, messages[0].role)
    assertEquals(SystemPrompts.generation(PromptVersion.CURRENT), messages[0].content)
    assertTrue(USER_FACING_DATE_RULE in messages[0].content)
    assertEquals(ChatRole.USER, messages[1].role)
    val user = messages[1].content
    val prefix =
      """
      Response language: English

      ## Today
      2026-12-06

      ## Seed
      synthetic seed

      ## Check-in
      """
        .trimIndent() + "\n"
    assertTrue(user.startsWith(prefix), user)
    assertTrue("Time: 40 min\n" in user, user)
    assertTrue("## Current workout\n${planJson()}\n" in user, user)
    assertTrue(
      "## Completed blocks\nBlocks 0 are done. Return them unchanged at the same positions." in
        user,
      user,
    )
    assertTrue("## Edits so far\nNone.\n" in user, user)
    assertTrue(
      """
      ## Feedback
      shoulder hurts

      $REWORK_INSTRUCTION
      """
        .trimIndent() in user,
      user,
    )
  }

  @Test
  fun `empty frozen set renders None and indices are sorted`() {
    val none =
      ReworkMessages.build(reworkContext, stored(), emptySet(), "feedback", TODAY)[1].content
    assertTrue("## Completed blocks\nNone.\n" in none, none)
    val sorted =
      ReworkMessages.build(reworkContext, stored(), setOf(2, 0), "feedback", TODAY)[1].content
    assertTrue("Blocks 0, 2 are done." in sorted, sorted)
  }

  @Test
  fun `edits so far carry both edits in time order with feedback and plan changes`() {
    val record = recordWithTwoEdits()
    val user =
      ReworkMessages.build(reworkContext, record, emptySet(), "new feedback", TODAY)[1].content
    val section = user.substringAfter("## Edits so far\n").substringBefore("\n\n## Feedback")
    val lines = section.lines().map { Json.parseToJsonElement(it).jsonObject }

    assertEquals(2, lines.size, section)
    assertEquals("ai_feedback", lines[0].getValue("source").jsonPrimitive.content)
    assertEquals("replace farmer carry", lines[0].getValue("feedback_text").jsonPrimitive.content)
    assertEquals(
      listOf("blocks[1].items[0]: farmer-carry -> sandbag"),
      lines[0].getValue("changes").jsonArray.map { it.jsonPrimitive.content },
    )
    assertEquals("manual", lines[1].getValue("source").jsonPrimitive.content)
    assertFalse(lines[1].containsKey("feedback_text"))
    assertEquals(
      listOf(
        """
        title: "Synthetic session" -> "Owner title"
        """
          .trimIndent(),
      ),
      lines[1].getValue("changes").jsonArray.map { it.jsonPrimitive.content },
    )
  }

  @Test
  fun `edits so far section is present and empty when the workout has no edits`() {
    val user =
      ReworkMessages.build(reworkContext, stored(), emptySet(), "feedback", TODAY)[1].content

    assertTrue("## Edits so far\nNone.\n" in user, user)
  }

  @Test
  fun `instruction forbids bringing back an exercise removed by an earlier edit`() {
    val user =
      ReworkMessages.build(reworkContext, stored(), emptySet(), "feedback", TODAY)[1].content

    assertTrue(NO_RESTORE_RULE in REWORK_INSTRUCTION, REWORK_INSTRUCTION)
    assertTrue(REWORK_INSTRUCTION in user, user)
  }

  @Test
  fun `instruction ends with the time budget rule`() {
    val user =
      ReworkMessages.build(reworkContext, stored(), emptySet(), "feedback", TODAY)[1].content

    assertTrue(METCON_REBUILD_RULE in REWORK_INSTRUCTION, REWORK_INSTRUCTION)
    assertTrue(TIME_BUDGET_RULE in REWORK_INSTRUCTION, REWORK_INSTRUCTION)
    assertTrue(REWORK_INSTRUCTION.endsWith(TIME_BUDGET_RULE), REWORK_INSTRUCTION)
    assertTrue(user.endsWith(REWORK_INSTRUCTION), user)
  }

  @Test
  fun `rework with onProgress delivers streaming progress events from sse client`() = runTest {
    val reworked = samplePlan("Reworked streamed")
    val body = planJson(reworked)
    val streamClient = sseChatClient(body, dispatcher = StandardTestDispatcher(testScheduler))
    val edits = mutableListOf<Pair<String, Edit>>()
    val reworker =
      ReworkWorkout(
        FakeSettings(ai, KEY),
        FakeProfile(profile),
        defaultPlaces,
        FakeEquipmentPool(),
        FakeCatalog(catalog),
        FakeWorkouts(listOf(stored()), mutableListOf(), edits),
        FakeJournal(null),
        ChatClientProvider { streamClient },
        FakeWeather(),
        fixedClock,
        zone,
      )
    val progress = mutableListOf<WorkoutStreamProgress>()
    try {
      val outcome = reworker.rework(ID, "lighter metcon") { progress += it }

      assertEquals(ReworkOutcome.Reworked, outcome)
      assertEquals(reworked, edits.single().second.after)
      assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress.first())
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, body.length, 3),
        progress.last(),
      )
      val receiving = progress.drop(1).dropLast(1)
      assertTrue(receiving.isNotEmpty())
      assertTrue(receiving.all { it.stage == WorkoutStreamStage.Receiving })
      assertEquals(listOf(0, 1, 2, 3), receiving.map { it.completedBlocks }.distinct())
    } finally {
      streamClient.close()
    }
  }

  @Test
  fun `workout reworker sam lambda supports default progress overload`() = runTest {
    val sam = WorkoutReworker { _, _ -> ReworkOutcome.Reworked }
    val outcome = sam.rework(ID, "feedback") {}
    assertEquals(ReworkOutcome.Reworked, outcome)
  }

  @Test
  fun `rework without a checkin keeps the place of the stored record`() = runTest {
    val park =
      Place(
        "park",
        "Riverside",
        PlaceType.Outdoors,
        mapOf<EquipmentRef, EquipmentStatus>(
          EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
        ),
      )
    val record = stored(recordCheckin = null).copy(placeId = "park")
    val env =
      Env(
        record = record,
        places = FakePlaces(listOf(park)),
        answers = listOf(answer(planJson(samplePlan("Reworked")))),
      )

    val outcome = env.reworker.rework(ID, "make it lighter")

    assertEquals(ReworkOutcome.Reworked, outcome)
    assertTrue("Name: Riverside" in env.userMessage(), env.userMessage())
  }

  @Test
  fun `rework system message uses the current prompt version`() {
    val messages = ReworkMessages.build(reworkContext, stored(), emptySet(), "feedback", TODAY)
    assertEquals(10, PromptVersion.CURRENT)
    assertEquals(SystemPrompts.generation(PromptVersion.CURRENT), messages.first().content)
  }

  @Test
  fun `rework fetches weather for the record place`() = runTest {
    val park =
      placeWith(inventory)
        .copy(
          id = "park",
          name = "Riverside",
          type = PlaceType.Outdoors,
          location = GeoPoint(52.52001, 13.40499),
          weatherMatters = true,
        )
    val record = stored(recordCheckin = null).copy(placeId = "park")
    val weather = FakeWeather(sampleForecast())
    val env =
      Env(
        record = record,
        places = FakePlaces(listOf(park)),
        weather = weather,
        answers = listOf(answer(planJson(samplePlan("Reworked")))),
      )

    assertEquals(ReworkOutcome.Reworked, env.reworker.rework(ID, "make it lighter"))
    assertEquals(1, weather.calls)
    assertEquals(GeoPoint(52.52001, 13.40499), weather.lastPoint)
    val line = env.userMessage().lines().last { "Weather" in it }
    assert(line.startsWith("Weather at 10:00: 28 °C")) { line }
  }
}
