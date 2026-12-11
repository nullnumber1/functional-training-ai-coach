package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CatalogTrimmerTest {
  @Test
  fun `a catalog that fits is kept whole and in order`() {
    val exercises = listOf(exercise("a"), exercise("b"), exercise("c"))

    assertEquals(
      exercises,
      CatalogTrimmer.select(
        exercises,
        emptySet(),
        TokenEstimator.estimate(CatalogTrimmer.render(exercises)),
      ),
    )
  }

  @Test
  fun `an exercise from history outranks unused exercises`() {
    val used = exercise("used")
    val unused = List(5) { exercise("other-$it") }
    val catalog = listOf(unused[0], used, unused[1], unused[2], unused[3], unused[4])
    val budget = TokenEstimator.estimate(CatalogTrimmer.render(listOf(used)))

    assertEquals(listOf(used), CatalogTrimmer.select(catalog, setOf("used"), budget))
  }

  @Test
  fun `unused exercises are spread evenly across patterns`() {
    val exercises =
      listOf(
        exercise("squat-1", pattern = MovementPattern.Squat),
        exercise("squat-2", pattern = MovementPattern.Squat),
        exercise("hinge-1", pattern = MovementPattern.Hinge),
        exercise("hinge-2", pattern = MovementPattern.Hinge),
        exercise("core-1", pattern = MovementPattern.Core),
        exercise("core-2", pattern = MovementPattern.Core),
      )
    val budget =
      TokenEstimator.estimate(
        CatalogTrimmer.render(listOf(exercises[0], exercises[2], exercises[4])),
      )

    assertEquals(
      listOf(exercises[0], exercises[2], exercises[4]),
      CatalogTrimmer.select(exercises, emptySet(), budget),
    )
  }

  @Test
  fun `an oversized history exercise does not make room for unused ones`() {
    val long = exercise("long", name = "A very long synthetic exercise name that costs tokens")
    val short = exercise("short")
    val unused = exercise("unused")
    val budget = TokenEstimator.estimate(CatalogTrimmer.render(listOf(short)))

    assertEquals(
      listOf(short),
      CatalogTrimmer.select(listOf(long, short, unused), setOf("long", "short"), budget),
    )
  }

  @Test
  fun `the rendered catalog never exceeds its token budget`() {
    val exercises =
      List(60) { index ->
        exercise(
          "ex-$index",
          pattern = MovementPattern.entries[index % MovementPattern.entries.size],
        )
      }

    listOf(0, 1, 50, 100, 250, 1_000).forEach { budget ->
      val rendered = CatalogTrimmer.render(CatalogTrimmer.select(exercises, emptySet(), budget))
      assertTrue(
        TokenEstimator.estimate(rendered) <= budget,
        "$budget tokens: rendered catalog costs ${TokenEstimator.estimate(rendered)}",
      )
    }
  }

  @Test
  fun `a compact line carries id name pattern and equipment only`() {
    assertEquals(
      "bench_press | Bench press | push_horizontal | barbell, bench",
      CatalogTrimmer.render(exercise()),
    )
  }

  @Test
  fun `a single equipment option renders exactly as before`() {
    val single = exercise(equipmentOptions = listOf(listOf(Equipment.Barbell, Equipment.Bench)))

    assertEquals(
      "bench_press | Bench press | push_horizontal | barbell, bench",
      CatalogTrimmer.render(single),
    )
  }

  @Test
  fun `all equipment options are listed in catalog order`() {
    val multi =
      exercise(
        equipment = listOf(Equipment.Barbell),
        equipmentOptions =
          listOf(
            listOf(Equipment.Barbell),
            listOf(Equipment.Dumbbell, Equipment.Bench),
            listOf(Equipment.Kettlebell),
          ),
      )

    assertEquals(
      "bench_press | Bench press | push_horizontal | barbell or dumbbell, bench or kettlebell",
      CatalogTrimmer.render(multi),
    )
  }

  @Test
  fun `an option with no equipment renders as none`() {
    val bodyweight =
      exercise(
        equipment = listOf(Equipment.Bodyweight),
        equipmentOptions = listOf(emptyList(), listOf(Equipment.PullUpBar)),
      )

    assertEquals(
      "bench_press | Bench press | push_horizontal | none or pull_up_bar",
      CatalogTrimmer.render(bodyweight),
    )
  }

  @Test
  fun `a kettlebell option keeps thruster visible in the catalog line`() {
    val thruster =
      exercise(
        id = "thruster",
        name = "Thruster",
        pattern = MovementPattern.Olympic,
        equipment = listOf(Equipment.Barbell),
        equipmentOptions = listOf(listOf(Equipment.Barbell), listOf(Equipment.Kettlebell)),
      )

    assertEquals(
      "thruster | Thruster | olympic | barbell or kettlebell",
      CatalogTrimmer.render(thruster),
    )
    assertTrue("kettlebell" in CatalogTrimmer.render(thruster))
  }

  @Test
  fun `trimming counts every equipment option`() {
    val thruster =
      exercise(
        id = "thruster",
        name = "Thruster",
        pattern = MovementPattern.Olympic,
        equipment = listOf(Equipment.Barbell),
        equipmentOptions =
          listOf(
            listOf(Equipment.Barbell),
            listOf(Equipment.Kettlebell),
            listOf(Equipment.Dumbbell, Equipment.Bench),
            listOf(Equipment.Rings, Equipment.Band, Equipment.MedicineBall),
          ),
      )
    // Covers only the flat barbell line rendered before equipment options were included.
    val budget = TokenEstimator.estimate("thruster | Thruster | olympic | barbell")

    assertEquals(emptyList(), CatalogTrimmer.select(listOf(thruster), setOf("thruster"), budget))
  }
}
