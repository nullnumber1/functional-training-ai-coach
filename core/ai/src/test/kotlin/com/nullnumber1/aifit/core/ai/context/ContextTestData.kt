package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import java.time.ZoneId
import kotlin.time.Instant

internal val testZone: ZoneId = ZoneId.of("UTC")

internal fun exercise(
  id: String = "bench_press",
  name: String = "Bench press",
  pattern: MovementPattern = MovementPattern.PushHorizontal,
  equipment: List<Equipment> = listOf(Equipment.Barbell, Equipment.Bench),
  equipmentOptions: List<List<Equipment>> = listOf(equipment),
): Exercise = Exercise(ExerciseId(id), name, pattern, equipment, equipmentOptions)

internal fun plan(title: String = "synthetic session"): WorkoutPlan =
  WorkoutPlan(
    title,
    "synthetic rationale",
    40,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(Item("bench_press", null, 3, 5, null, null, null, null, 90, null)),
        null,
      ),
    ),
  )

internal fun record(
  id: String,
  instant: String,
  status: WorkoutStatus = WorkoutStatus.Completed,
  edits: List<Edit> = emptyList(),
  completedBlocks: Set<Int> = emptySet(),
): WorkoutRecord =
  WorkoutRecord(
    id,
    Instant.parse(instant),
    status,
    null,
    plan(),
    1,
    edits,
    listOf(SetLog(0, 0, 0, 50.0, 5, null, true)),
    emptyList(),
    if (status == WorkoutStatus.Completed) Feedback(6, "felt good", emptyMap()) else null,
    if (status == WorkoutStatus.Completed) Instant.parse(instant) else null,
    completedBlocks,
  )

internal fun emptySummary(daysSinceLastWorkout: Int? = null): HistorySummary =
  HistorySummary(0, daysSinceLastWorkout, emptyList(), emptyList(), emptyList(), emptyList())

internal val testPlace =
  Place(
    "gym",
    "Test gym",
    PlaceType.Gym,
    mapOf(
      EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
      EquipmentRef.BuiltIn(Equipment.Rower) to EquipmentStatus.Missing,
    ),
  )

internal fun input(
  workouts: List<WorkoutRecord> = emptyList(),
  budget: Int = Int.MAX_VALUE,
  journal: String? = null,
  catalog: List<Exercise> = listOf(exercise()),
  seed: String = "synthetic seed",
  frequency: Int = 3,
  place: Place = testPlace,
  places: List<Place> = listOf(place),
  customNames: Map<String, String> = emptyMap(),
  carried: Set<EquipmentRef> = emptySet(),
  placeNames: Map<String, String> = emptyMap(),
  summary: HistorySummary = emptySummary(),
): CoachContextInput =
  CoachContextInput(
    seed = seed,
    frequencyPerWeek = frequency,
    place = place,
    places = places,
    customNames = customNames,
    carried = carried,
    placeNames = placeNames,
    catalog = catalog,
    recentWorkouts = workouts,
    summary = summary,
    journal = journal,
    zone = testZone,
    tokenBudget = budget,
  )
