package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.ai.prompt.GenerationMessages
import com.nullnumber1.aifit.core.catalog.AssetOpener
import com.nullnumber1.aifit.core.catalog.CatalogSource
import com.nullnumber1.aifit.core.catalog.available
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.SchemaDialect
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val TOTAL_TOKEN_BUDGET = 16_000
private const val CATALOG_TOKEN_LIMIT = 10_000

/**
 * Checks the real free-exercise-db asset (requirements F12) instead of a synthetic catalog. The
 * source is the checked-in file of the sibling module, decoded by the same [CatalogSource] the app
 * uses; the path is relative to the Gradle working directory of `:core:ai`.
 */
private val assets = File("../catalog/src/main/assets")
private val opener = AssetOpener { path -> File(assets, path).inputStream() }
private val bundled by lazy { CatalogSource.bundled(opener).flatMap(CatalogSource::load) }

/** Starting inventory from requirements F2: rings and wall ball stay unverified. */
private val starterInventory: Map<Equipment, EquipmentStatus> =
  Equipment.entries
    .associateWith { EquipmentStatus.Unverified }
    .toMutableMap()
    .apply {
      set(Equipment.Barbell, EquipmentStatus.Available)
      set(Equipment.Dumbbell, EquipmentStatus.Available)
      set(Equipment.Kettlebell, EquipmentStatus.Available)
      set(Equipment.PullUpBar, EquipmentStatus.Available)
      set(Equipment.Box, EquipmentStatus.Available)
      set(Equipment.MedicineBall, EquipmentStatus.Available)
      set(Equipment.Rower, EquipmentStatus.Available)
      set(Equipment.SkiErg, EquipmentStatus.Available)
      set(Equipment.AirBike, EquipmentStatus.Available)
      set(Equipment.AirRunner, EquipmentStatus.Available)
      set(Equipment.JumpRope, EquipmentStatus.Available)
    }
    .toMap()

private fun realInput(
  workouts: List<WorkoutRecord> = emptyList(),
  usedExerciseIds: Set<String> = emptySet(),
): CoachContextInput =
  CoachContextInput(
    seed = "synthetic seed",
    frequencyPerWeek = 3,
    place =
      Place(
        "gym",
        "Gym",
        PlaceType.Gym,
        starterInventory.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) },
      ),
    places = emptyList(),
    catalog = bundled.filter { it.available(starterInventory) },
    recentWorkouts = workouts,
    summary = emptySummary(),
    journal = null,
    zone = testZone,
    tokenBudget =
      GenerationMessages.contextBudget(TOTAL_TOKEN_BUDGET, null, SchemaDialect.Anthropic),
    usedExerciseIds = usedExerciseIds,
  )

private fun historyRecord(index: Int): WorkoutRecord {
  val at = Instant.fromEpochMilliseconds(1_794_000_000_000L + index * 86_400_000L)
  val plan =
    WorkoutPlan(
      "Workout ${index.toString().padStart(2, '0')}",
      "Synthetic rationale.",
      40,
      listOf(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("used-in-history", null, 3, 8, null, null, null, null, 90, null)),
          null,
        ),
      ),
    )
  return WorkoutRecord(
    "w$index",
    at,
    WorkoutStatus.Completed,
    null,
    plan,
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    Feedback(6, "ok", emptyMap()),
    at,
  )
}

class RealCatalogBudgetTest {
  @Test
  fun `starter inventory keeps the real catalog section below ten thousand tokens`() {
    val input = realInput()
    val context = ContextBuilder.build(input)
    val catalog = context.sections.first { it.title == "Catalog" }
    val tokens = TokenEstimator.estimate(catalog.body)

    assertTrue(
      catalog.body.lines().size > 100,
      "The catalog was trimmed to ${catalog.body.lines().size} exercises",
    )
    assertTrue(tokens <= CATALOG_TOKEN_LIMIT, "The catalog is $tokens tokens")
    assertTrue(
      context.estimatedTokens <= input.tokenBudget,
      "The context is ${context.estimatedTokens} tokens, budget ${input.tokenBudget}",
    )
  }

  @Test
  fun `three newest workouts still fit with the real catalog`() {
    val input = realInput(workouts = (0 until 12).map(::historyRecord).reversed())
    val context = ContextBuilder.build(input)
    val rendered = context.render()

    listOf("Workout 11", "Workout 10", "Workout 09").forEach {
      assertTrue(
        it in rendered,
        "$it is missing: ids=${context.includedWorkoutIds}, tokens=${context.estimatedTokens}, " +
          "budget=${input.tokenBudget}",
      )
    }
    assertTrue(context.estimatedTokens <= input.tokenBudget)
  }

  @Test
  fun `an exercise used in history survives trimming of the real catalog`() {
    val target = bundled.filter { it.available(starterInventory) }.last()
    val overhead = ContextBuilder.build(realInput().copy(catalog = emptyList())).estimatedTokens
    // Budget for exactly one compact line of the history exercise on top of the other sections.
    val budget = overhead + TokenEstimator.estimate(CatalogTrimmer.render(target)) + 1
    val input = realInput(usedExerciseIds = setOf(target.id.value)).copy(tokenBudget = budget)

    val catalog = ContextBuilder.build(input).sections.first { it.title == "Catalog" }

    assertEquals(listOf(target.id.value), catalog.body.lines().map { it.substringBefore(" | ") })
  }
}
