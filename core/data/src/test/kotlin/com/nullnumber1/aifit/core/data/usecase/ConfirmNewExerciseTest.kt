package com.nullnumber1.aifit.core.data.usecase

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.db.DbTransaction
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.FrozenBlockEditException
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.requirePlanReplacement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val WORKOUT_ID = "w1"
private const val CUSTOM_ID = "custom_box_jump"
private val AT = Instant.parse("2026-12-06T09:00:00Z")

class ConfirmNewExerciseTest {

  @Test
  fun `confirmation adds a custom exercise and saves one manual edit`() = runTest {
    val proposed = newExercise("Box Jump")
    val first =
      block(
        item(exerciseId = "existing_squat"),
        item(newExercise = proposed, sets = 5, reps = 12, restSec = 90, note = "synthetic note"),
      )
    val second = block(item(exerciseId = "existing_plank"))
    val plan = plan(first, second)
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()

    val id =
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 1)

    assertEquals(ExerciseId(CUSTOM_ID), id)
    assertEquals(listOf(proposed), catalog.added)
    val (workoutId, edit) = workouts.applied.single()
    assertEquals(WORKOUT_ID, workoutId)
    assertEquals(AT, edit.at)
    assertEquals(EditSource.Manual, edit.source)
    assertNull(edit.feedbackText)
    assertEquals(plan, edit.before)
    assertEquals(
      plan(
        block(
          item(exerciseId = "existing_squat"),
          item(exerciseId = CUSTOM_ID, sets = 5, reps = 12, restSec = 90, note = "synthetic note"),
        ),
        second,
      ),
      edit.after,
    )
  }

  @Test
  fun `all items proposing the same name are replaced in the same edit`() = runTest {
    val proposed = newExercise("Box Jump")
    val sameName = newExercise("box jump")
    val different = newExercise("Other Move")
    val first = block(item(newExercise = proposed, reps = 12), item(newExercise = different))
    val second = block(item(newExercise = sameName, reps = 8))
    val plan = plan(first, second)
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()

    ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
      .confirm(WORKOUT_ID, 0, 0)

    assertEquals(listOf(proposed), catalog.added)
    val edit = workouts.applied.single().second
    assertEquals(plan, edit.before)
    assertEquals(
      plan(
        block(item(exerciseId = CUSTOM_ID, reps = 12), item(newExercise = different)),
        block(item(exerciseId = CUSTOM_ID, reps = 8)),
      ),
      edit.after,
    )
  }

  @Test
  fun `item without newExercise fails without side effects`() = runTest {
    val plan = plan(block(item(exerciseId = "existing_squat")))
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()

    assertFailsWith<IllegalStateException> {
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 0)
    }

    assertTrue(catalog.added.isEmpty())
    assertTrue(workouts.applied.isEmpty())
  }

  @Test
  fun `unknown workout fails with IllegalArgumentException`() = runTest {
    val workouts = FakeWorkouts()
    val catalog = FakeCatalog()

    assertFailsWith<IllegalArgumentException> {
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 0)
    }

    assertTrue(catalog.added.isEmpty())
    assertTrue(workouts.applied.isEmpty())
  }

  @Test
  fun `proposal in a locked block fails before the catalog is written`() = runTest {
    val plan = plan(block(item(newExercise = newExercise("Box Jump"))))
    val workouts = FakeWorkouts(record(plan, completedBlocks = setOf(0)))
    val catalog = FakeCatalog()

    val error =
      assertFailsWith<FrozenBlockEditException> {
        ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
          .confirm(WORKOUT_ID, 0, 0)
      }

    assertEquals(0, error.blockIndex)
    assertTrue(catalog.added.isEmpty())
    assertTrue(workouts.applied.isEmpty())
  }

  @Test
  fun `proposals in locked blocks keep their snapshot`() = runTest {
    val proposed = newExercise("Box Jump")
    val lockedBlock = block(item(newExercise = newExercise("BOX JUMP")))
    val plan = plan(block(item(newExercise = proposed)), lockedBlock)
    val workouts = FakeWorkouts(record(plan, completedBlocks = setOf(1)))
    val catalog = FakeCatalog()

    val id =
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 0)

    assertEquals(ExerciseId(CUSTOM_ID), id)
    assertEquals(listOf(proposed), catalog.added)
    val edit = workouts.applied.single().second
    assertEquals(
      plan(block(item(exerciseId = CUSTOM_ID)), lockedBlock),
      edit.after,
    )
  }

  @Test
  fun `a workout cancelled before the edit leaves the catalog untouched`() = runTest {
    val plan = plan(block(item(newExercise = newExercise("Box Jump"))))
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()
    workouts.beforeSecondGet = { workouts.cancel(WORKOUT_ID) }

    val error =
      assertFailsWith<IllegalArgumentException> {
        ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
          .confirm(WORKOUT_ID, 0, 0)
      }

    assertTrue("Cancelled" in error.message.orEmpty())
    assertTrue(catalog.added.isEmpty())
    assertTrue(workouts.applied.isEmpty())
  }

  @Test
  fun `a plan changed before the edit is read again`() = runTest {
    val proposed = newExercise("Box Jump")
    val stalePlan = plan(block(item(newExercise = proposed, reps = 1)))
    val freshPlan = plan(block(item(newExercise = proposed, reps = 2)))
    val workouts = FakeWorkouts(record(stalePlan))
    val catalog = FakeCatalog()
    workouts.beforeSecondGet = { workouts.replacePlan(WORKOUT_ID, freshPlan) }

    val id =
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 0)

    assertEquals(ExerciseId(CUSTOM_ID), id)
    assertEquals(listOf(proposed), catalog.added)
    val edit = workouts.applied.single().second
    assertEquals(freshPlan, edit.before)
    assertEquals(plan(block(item(exerciseId = CUSTOM_ID, reps = 2))), edit.after)
  }

  @Test
  fun `out of range indices fail without side effects`() = runTest {
    val plan = plan(block(item(newExercise = newExercise("Box Jump"))))
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()
    val confirmer = ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())

    assertFailsWith<IllegalArgumentException> { confirmer.confirm(WORKOUT_ID, 1, 0) }
    assertFailsWith<IllegalArgumentException> { confirmer.confirm(WORKOUT_ID, 0, 1) }

    assertTrue(catalog.added.isEmpty())
    assertTrue(workouts.applied.isEmpty())
  }

  @Test
  fun `every replacement uses the id returned by the catalog`() = runTest {
    val proposed = newExercise("Kettlebell Swing")
    val plan =
      plan(block(item(newExercise = proposed), item(newExercise = newExercise("kettlebell swing"))))
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()

    val id =
      ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())
        .confirm(WORKOUT_ID, 0, 0)

    assertEquals(ExerciseId("custom_kettlebell_swing"), id)
    assertEquals(
      listOf("custom_kettlebell_swing", "custom_kettlebell_swing"),
      workouts.applied.single().second.after.blocks[0].items.map { it.exerciseId },
    )
  }

  @Test
  fun `catalog write and plan edit share one transaction`() = runTest {
    val plan = plan(block(item(newExercise = newExercise("Box Jump"))))
    val workouts = FakeWorkouts(record(plan))
    val catalog = FakeCatalog()
    val transactions = TrackingTransactions()
    val depths = mutableListOf<Int>()
    workouts.onWrite = { depths += transactions.depth }
    catalog.onWrite = { depths += transactions.depth }

    ConfirmNewExercise(workouts, catalog, FixedClock(AT), transactions).confirm(WORKOUT_ID, 0, 0)

    assertEquals(1, transactions.calls)
    assertEquals(listOf(1, 1), depths)
  }

  @Test
  fun `two simultaneous confirmations add one custom exercise`() = runTest {
    val proposed = newExercise("Box Jump")
    val plan = plan(block(item(newExercise = proposed)))
    val workouts = FakeWorkouts(record(plan))
    val catalog = GatedCatalog()
    val confirmer = ConfirmNewExercise(workouts, catalog, FixedClock(AT), DirectTransactions())

    val first = async { runCatching { confirmer.confirm(WORKOUT_ID, 0, 0) } }
    val second = async { runCatching { confirmer.confirm(WORKOUT_ID, 0, 0) } }
    advanceUntilIdle()
    catalog.releaseFirst.complete(Unit)
    advanceUntilIdle()

    first.await()
    second.await()
    assertEquals(listOf(proposed), catalog.added)
    assertEquals(1, workouts.applied.size)
  }

  private fun newExercise(name: String) =
    NewExercise(
      name = name,
      pattern = MovementPattern.Cardio,
      equipment = listOf(Equipment.Box),
      description = "Synthetic instruction.",
    )

  private fun item(
    exerciseId: String? = null,
    newExercise: NewExercise? = null,
    sets: Int = 3,
    reps: Int = 10,
    restSec: Int = 60,
    note: String? = null,
  ) =
    Item(
      exerciseId = exerciseId,
      newExercise = newExercise,
      sets = sets,
      reps = reps,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = restSec,
      note = note,
    )

  private fun block(vararg items: Item) =
    Block(
      kind = BlockKind.Strength,
      format = BlockFormat.Sets,
      timer = TimerSpec(null, null, null, null, null, 3),
      items = items.toList(),
      note = null,
    )

  private fun plan(vararg blocks: Block) =
    WorkoutPlan(
      title = "Synthetic plan",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 40,
      blocks = blocks.toList(),
    )

  private fun record(plan: WorkoutPlan, completedBlocks: Set<Int> = emptySet()) =
    WorkoutRecord(
      id = WORKOUT_ID,
      createdAt = AT,
      status = WorkoutStatus.Generated,
      checkin = null,
      plan = plan,
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
      completedBlocks = completedBlocks,
    )
}

/** Runs the block inline; depth lets a test verify that both writes share one transaction. */
private class DirectTransactions : DbTransaction {
  override suspend fun <T> run(block: suspend () -> T): T = block()
}

private class TrackingTransactions : DbTransaction {
  var depth = 0
    private set

  var calls = 0
    private set

  override suspend fun <T> run(block: suspend () -> T): T {
    calls++
    depth++
    return try {
      block()
    } finally {
      depth--
    }
  }
}

/** Deterministic clock: the edit time is asserted exactly, no real time passes in the test. */
private class FixedClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

private fun unused(): Nothing = error("not used in this test")

/**
 * In-memory double with the rejection rules of the Room repository: an editable status, a `before`
 * plan that matches the stored one and unchanged frozen blocks. [beforeSecondGet] emulates a
 * concurrent change between the two reads of one confirmation.
 */
private class FakeWorkouts(vararg records: WorkoutRecord) : WorkoutRepository {
  private val byId = records.associateBy { it.id }.toMutableMap()
  val applied = mutableListOf<Pair<String, Edit>>()
  var beforeSecondGet: (suspend () -> Unit)? = null
  var onWrite: (() -> Unit)? = null
  private var reads = 0

  override suspend fun get(id: String): WorkoutRecord? {
    reads++
    if (reads == 2) beforeSecondGet?.invoke()
    return byId[id]
  }

  override suspend fun applyEdit(id: String, edit: Edit) {
    onWrite?.invoke()
    val current = requireNotNull(byId[id]) { "Workout not found: $id" }
    check(current.status == WorkoutStatus.Generated || current.status == WorkoutStatus.InProgress) {
      "Cannot edit a ${current.status} workout: $id"
    }
    check(current.plan == edit.before) { "Edit of $id is based on a stale plan" }
    current.requirePlanReplacement(edit.after)
    byId[id] = current.copy(plan = edit.after, edits = listOf(edit) + current.edits)
    applied += id to edit
  }

  /** Emulates a write from another caller that happens between the two reads. */
  suspend fun replacePlan(id: String, plan: WorkoutPlan) {
    val current = requireNotNull(byId[id]) { "Workout not found: $id" }
    byId[id] = current.copy(plan = plan)
  }

  override fun observeAll(): Flow<List<WorkoutRecord>> = unused()

  override fun observe(id: String): Flow<WorkoutRecord?> = unused()

  override fun observeNext(): Flow<WorkoutRecord?> = unused()

  override suspend fun recent(limit: Int): List<WorkoutRecord> = unused()

  override suspend fun completedCount(): Int = unused()

  override suspend fun all(): List<WorkoutRecord> = unused()

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = unused()

  override suspend fun start(id: String) = unused()

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = unused()

  override suspend fun logSet(id: String, log: SetLog) = unused()

  override suspend fun saveMetconResult(id: String, result: MetconResult) = unused()

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = unused()

  override suspend fun cancel(id: String) {
    val current = requireNotNull(byId[id]) { "Workout not found: $id" }
    byId[id] = current.copy(status = WorkoutStatus.Cancelled)
  }

  override suspend fun restart(id: String) = unused()

  override suspend fun delete(id: String) = unused()

  override suspend fun replaceAll(records: List<WorkoutRecord>) = unused()

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = unused()
}

private class FakeCatalog : CatalogRepository {
  val added = mutableListOf<NewExercise>()
  var onWrite: (() -> Unit)? = null

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId {
    onWrite?.invoke()
    added += newExercise
    return ExerciseId("custom_" + newExercise.name.lowercase().replace(' ', '_'))
  }

  override fun observeAll(): Flow<List<Exercise>> = unused()

  override suspend fun all(): List<Exercise> = unused()

  override suspend fun custom(): List<Exercise> = unused()

  override suspend fun replaceCustom(exercises: List<Exercise>) = unused()
}

/** Holds the first catalog write so a second confirmation reaches it before the first completes. */
private class GatedCatalog : CatalogRepository {
  val added = mutableListOf<NewExercise>()
  val releaseFirst = CompletableDeferred<Unit>()
  private var first = true

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId {
    if (first) {
      first = false
      releaseFirst.await()
    }
    added += newExercise
    return ExerciseId(CUSTOM_ID)
  }

  override fun observeAll(): Flow<List<Exercise>> = unused()

  override suspend fun all(): List<Exercise> = unused()

  override suspend fun custom(): List<Exercise> = unused()

  override suspend fun replaceCustom(exercises: List<Exercise>) = unused()
}
