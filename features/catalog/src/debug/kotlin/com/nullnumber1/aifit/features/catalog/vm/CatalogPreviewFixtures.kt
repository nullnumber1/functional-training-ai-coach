package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

internal val catalogZone: ZoneId = ZoneId.of("UTC")

private val timer = TimerSpec(null, null, null, null, null, null)

private fun exercise(
  id: String,
  name: String,
  pattern: MovementPattern,
  equipment: Equipment,
  custom: Boolean = false,
) = Exercise(ExerciseId(if (custom) "custom_$id" else id), name, pattern, listOf(equipment))

private fun item(id: String? = "squat") = Item(id, null, 3, 5, null, null, null, null, null, null)

private fun proposal() =
  Item(
    null,
    NewExercise(
      "Bird dog",
      MovementPattern.Core,
      listOf(Equipment.Bodyweight),
      "Opposite arm and leg reach.",
    ),
    3,
    5,
    null,
    null,
    null,
    null,
    null,
    null,
  )

private fun plan(vararg items: Item) =
  WorkoutPlan(
    "Synthetic session",
    "Synthetic rationale",
    45,
    listOf(Block(BlockKind.Strength, BlockFormat.Sets, timer, items.toList(), null)),
  )

internal fun generated(
  id: String = "next-1",
  status: WorkoutStatus = WorkoutStatus.Generated,
  proposed: Boolean = true,
) =
  WorkoutRecord(
    id,
    Instant.parse("2026-12-07T09:00:00Z"),
    status,
    null,
    if (proposed) plan(proposal(), item()) else plan(item()),
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    null,
    null,
  )

internal fun completed(id: String, at: String, vararg logs: SetLog) =
  WorkoutRecord(
    id,
    Instant.parse(at),
    WorkoutStatus.Completed,
    null,
    plan(item()),
    1,
    emptyList(),
    logs.toList(),
    emptyList(),
    Feedback(5, null, emptyMap()),
    Instant.parse(at),
    setOf(0),
  )

internal class FakeCatalog(
  exercises: List<Exercise> =
    listOf(
      exercise("squat", "Back squat", MovementPattern.Squat, Equipment.Barbell),
      exercise("goblet_squat", "Goblet squat", MovementPattern.Squat, Equipment.Dumbbell),
      exercise("ring_dip", "Ring dip", MovementPattern.PushVertical, Equipment.Rings),
      exercise("bear_crawl", "Bear crawl", MovementPattern.Carry, Equipment.Bodyweight, true),
    ),
) : CatalogRepository {
  private val all = MutableStateFlow(exercises)

  fun publish(exercises: List<Exercise>) {
    all.value = exercises
  }

  override fun observeAll(): Flow<List<Exercise>> = all.asStateFlow()

  override suspend fun all() = all.value

  override suspend fun custom() = all.value.filter { it.id.isCustom() }

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId {
    val id = ExerciseId("custom_${newExercise.name.lowercase().replace(' ', '_')}")
    publish(
      all.value +
        Exercise(
          id,
          newExercise.name,
          newExercise.pattern,
          newExercise.equipment,
          instructions = listOf(newExercise.description),
        ),
    )
    return id
  }

  override suspend fun replaceCustom(exercises: List<Exercise>) = Unit
}

internal class FakeEquipment(
  statuses: Map<Equipment, EquipmentStatus> =
    mapOf(
      Equipment.Barbell to EquipmentStatus.Available,
      Equipment.Dumbbell to EquipmentStatus.Available,
      Equipment.Rings to EquipmentStatus.Missing,
    ),
) : EquipmentRepository {
  private val all = MutableStateFlow(statuses)

  override fun observe(): Flow<Map<Equipment, EquipmentStatus>> = all.asStateFlow()

  override suspend fun current() = all.value

  override suspend fun setStatus(equipment: Equipment, status: EquipmentStatus) {
    all.value = all.value + (equipment to status)
  }

  override suspend fun replaceAll(statuses: Map<Equipment, EquipmentStatus>) {
    all.value = statuses
  }
}

internal class FakeWorkouts(records: List<WorkoutRecord> = emptyList()) : WorkoutRepository {
  private val all = MutableStateFlow(records)

  fun publish(records: List<WorkoutRecord>) {
    all.value = records
  }

  override fun observeAll(): Flow<List<WorkoutRecord>> = all.asStateFlow()

  override fun observe(id: String) = all.map { rows -> rows.firstOrNull { it.id == id } }

  override suspend fun get(id: String) = all.value.firstOrNull { it.id == id }

  override fun observeNext() = all.map { rows ->
    rows.firstOrNull { it.status == WorkoutStatus.InProgress }
      ?: rows.firstOrNull { it.status == WorkoutStatus.Generated }
  }

  override suspend fun recent(limit: Int) =
    all.value.filter { it.status == WorkoutStatus.Completed }.take(limit)

  override suspend fun completedCount() = all.value.count { it.status == WorkoutStatus.Completed }

  override suspend fun all() = all.value

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = error("catalog VMs only read workouts")

  override suspend fun applyEdit(id: String, edit: Edit) {
    all.value = all.value.map { if (it.id == id) it.copy(plan = edit.after) else it }
  }

  override suspend fun start(id: String) = Unit

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = Unit

  override suspend fun logSet(id: String, log: SetLog) = Unit

  override suspend fun saveMetconResult(id: String, result: MetconResult) = Unit

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = Unit

  override suspend fun cancel(id: String) = Unit

  override suspend fun restart(id: String) = Unit

  override suspend fun delete(id: String) = Unit

  override suspend fun replaceAll(records: List<WorkoutRecord>) {
    all.value = records
  }

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean {
    if (all.value.any { it.id == record.id }) return false
    all.value = all.value + record
    return true
  }
}

/** Holds a call until [gate] completes so tests can inspect the in-flight `confirming` key. */
internal class FakeConfirmer(
  private val gate: CompletableDeferred<Unit>? = null,
  private val failure: Exception? = null,
) : NewExerciseConfirmer {
  val calls = mutableListOf<Triple<String, Int, Int>>()

  override suspend fun confirm(workoutId: String, blockIndex: Int, itemIndex: Int): ExerciseId {
    calls += Triple(workoutId, blockIndex, itemIndex)
    gate?.await()
    if (failure != null) throw failure
    return ExerciseId("custom_confirmed")
  }
}

@Preview(name = "Catalog route")
@Composable
private fun CatalogRoutePreview() {
  val viewModel = remember {
    CatalogViewModel(
      FakeCatalog(),
      FakeEquipment(),
      FakeWorkouts(listOf(generated())),
      FakeConfirmer(),
    )
  }
  AppTheme { Surface { CatalogRoute(viewModel, onOpen = {}) } }
}

@Preview(name = "Exercise detail route")
@Composable
private fun ExerciseDetailRoutePreview() {
  val viewModel = remember {
    ExerciseDetailViewModel(
      "squat",
      FakeCatalog(),
      FakeWorkouts(
        listOf(completed("w1", "2026-12-05T12:00:00Z", SetLog(0, 0, 0, 60.0, 5, null, true))),
      ),
      catalogZone,
    )
  }
  AppTheme { Surface { ExerciseDetailRoute(viewModel, onBack = {}) } }
}
