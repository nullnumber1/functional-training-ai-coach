package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.ZoneId
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal val historyZone: ZoneId = ZoneId.of("UTC")

private val timer = TimerSpec(null, null, null, null, null, null)

private fun item(id: String, sets: Int? = 3, reps: Int? = 8) =
  Item(id, null, sets, reps, null, null, null, null, null, null)

private val plan =
  WorkoutPlan(
    "Morning strength",
    "Push and pull in balance.",
    54,
    listOf(
      Block(BlockKind.Strength, BlockFormat.Sets, timer, listOf(item("squat", 3, 5)), null),
      Block(
        BlockKind.Metcon,
        BlockFormat.ForTime,
        TimerSpec(null, 240, null, null, null, null),
        listOf(
          Item(
            null,
            NewExercise(
              "Burpee",
              MovementPattern.Cardio,
              listOf(Equipment.Bodyweight),
              "Synthetic",
            ),
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
          ),
        ),
        null,
      ),
    ),
  )

private val edited =
  plan.copy(
    blocks = listOf(plan.blocks[0].copy(items = listOf(item("squat", 4, 6))), plan.blocks[1]),
  )

internal val completedWorkout =
  WorkoutRecord(
    "w1",
    Instant.fromEpochMilliseconds(1_796_000_000_000L),
    WorkoutStatus.Completed,
    Checkin(60, 3, emptyList(), "Busy rack"),
    plan,
    1,
    listOf(
      Edit(
        Instant.fromEpochMilliseconds(1_796_000_120_000L),
        com.nullnumber1.aifit.core.model.history.EditSource.Manual,
        null,
        plan,
        edited,
      ),
    ),
    listOf(SetLog(0, 0, 1, 62.5, 5, null, true), SetLog(0, 0, 0, 60.0, 5, null, true)),
    listOf(MetconResult(1, 5, 12, null, false)),
    Feedback(7, "Felt strong", mapOf(0 to BlockRating.Hard)),
    Instant.fromEpochMilliseconds(1_796_003_240_000L),
    setOf(0, 1),
    startedAt = Instant.fromEpochMilliseconds(1_796_000_000_000L),
    placeId = DEFAULT_PLACE_ID,
  )

internal fun generatedWorkout(id: String, at: Instant) =
  WorkoutRecord(
    id,
    at,
    WorkoutStatus.Generated,
    null,
    plan.copy(title = "Scheduled session"),
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    null,
    null,
  )

internal class FakeWorkouts(
  records: List<WorkoutRecord> = emptyList(),
  var failure: Throwable? = null,
  private val placeNames: Map<String, String> =
    mapOf("gym" to "Gym", "outdoors" to "Outdoors", "home" to "Home"),
) : WorkoutRepository {
  private val all = MutableStateFlow(records)

  fun publish(records: List<WorkoutRecord>) {
    all.value = records
  }

  override fun observeAll(): Flow<List<WorkoutRecord>> =
    failure?.let { failure -> flow { throw failure } } ?: all.asStateFlow()

  override fun observe(id: String) =
    failure?.let { failure -> flow { throw failure } }
      ?: all.map { rows -> rows.firstOrNull { it.id == id } }

  override suspend fun get(id: String) = all.value.firstOrNull { it.id == id }

  override fun observeNext() = all.map { it.firstOrNull() }

  override suspend fun recent(limit: Int) = all.value.take(limit)

  override suspend fun completedCount() = all.value.count { it.status == WorkoutStatus.Completed }

  override suspend fun all() = all.value

  override fun observePlaceNames(): Flow<Map<String, String>> = flowOf(placeNames)

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = error("history tests only read workouts")

  override suspend fun applyEdit(id: String, edit: Edit) = Unit

  override suspend fun start(id: String) = Unit

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = Unit

  override suspend fun logSet(id: String, log: SetLog) = Unit

  override suspend fun saveMetconResult(id: String, result: MetconResult) = Unit

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = Unit

  override suspend fun cancel(id: String) = Unit

  override suspend fun restart(id: String) = Unit

  val deletions = mutableListOf<String>()
  var deleteFailure: Throwable? = null

  override suspend fun delete(id: String) {
    // Record attempts, including failed ones, so a retry can be asserted too.
    deletions.add(id)
    deleteFailure?.let { throw it }
    all.value = all.value.filterNot { it.id == id }
  }

  override suspend fun replaceAll(records: List<WorkoutRecord>) {
    all.value = records
  }

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean {
    if (all.value.any { it.id == record.id }) return false
    all.value = all.value + record
    return true
  }
}

/** Synthetic catalog; tests pass their own exercises to resolve names and techniques. */
internal class FakeCatalog(
  private val all: List<Exercise> =
    listOf(
      Exercise(ExerciseId("squat"), "Back squat", MovementPattern.Squat, listOf(Equipment.Barbell)),
    ),
) : CatalogRepository {

  override fun observeAll(): Flow<List<Exercise>> = flowOf(all)

  override suspend fun all() = all

  override suspend fun custom() = emptyList<Exercise>()

  override suspend fun addCustom(newExercise: NewExercise) = ExerciseId("custom_test")

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit
}
