package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals

class PlanDiffTest {
  private val base = samplePlan("Base")
  private val block = base.blocks[0]
  private val item = block.items[0]

  @Test
  fun `equal plans produce no lines`() {
    assertEquals(emptyList(), planDiff(base, base.copy()))
  }

  @Test
  fun `plan fields are reported in the fixed diff order`() {
    val after = base.copy(title = "After", estimatedMinutes = 45, rationale = "Another reason.")

    assertEquals(
      listOf(
        """title: "Base" -> "After"""",
        "estimatedMinutes: 60 -> 45",
        "rationale changed",
      ),
      planDiff(base, after),
    )
  }

  @Test
  fun `added and removed blocks use serial names and item count`() {
    val extra =
      block.copy(
        kind = BlockKind.Metcon,
        format = BlockFormat.ForTime,
        items = listOf(item, item),
      )
    val withExtra = base.copy(blocks = base.blocks + extra)

    assertEquals(
      listOf("blocks[1] added: metcon for_time (2 items)"),
      planDiff(base, withExtra),
    )
    assertEquals(
      listOf("blocks[1] removed: metcon for_time"),
      planDiff(withExtra, base),
    )
  }

  @Test
  fun `block changes cover kind format timer and note`() {
    val changed =
      block.copy(
        kind = BlockKind.Metcon,
        format = BlockFormat.Amrap,
        timer = block.timer.copy(durationSec = 720, rounds = 4),
        note = "Keep the pace.",
      )

    assertEquals(
      listOf(
        "blocks[0].kind: strength -> metcon",
        "blocks[0].format: sets -> amrap",
        "blocks[0].timer.durationSec: null -> 720",
        "blocks[0].timer.rounds: null -> 4",
        "blocks[0].note changed",
      ),
      planDiff(base, base.copy(blocks = listOf(changed))),
    )

    val timed = base.copy(blocks = listOf(block.copy(timer = block.timer.copy(durationSec = 600))))
    assertEquals(
      listOf("blocks[0].timer.durationSec: 600 -> null"),
      planDiff(timed, base),
    )
  }

  @Test
  fun `items report substitutions additions and removals by index`() {
    val other = item.copy(exerciseId = "dumbbell_bench_press")
    val withExtra = base.copy(blocks = listOf(block.copy(items = listOf(other, item))))

    assertEquals(
      listOf(
        "blocks[0].items[0]: barbell_back_squat -> dumbbell_bench_press",
        "blocks[0].items[1] added: barbell_back_squat",
      ),
      planDiff(base, withExtra),
    )
    assertEquals(
      listOf(
        "blocks[0].items[0]: dumbbell_bench_press -> barbell_back_squat",
        "blocks[0].items[1] removed: barbell_back_squat",
      ),
      planDiff(withExtra, base),
    )
  }

  @Test
  fun `new exercise is shown with its name in quotes`() {
    val proposed =
      NewExercise(
        name = "Turkish get-up",
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Kettlebell),
        description = "Get up with the kettlebell.",
      )
    val changed = block.copy(items = listOf(item.copy(exerciseId = null, newExercise = proposed)))

    assertEquals(
      listOf("blocks[0].items[0]: barbell_back_squat -> new:\"Turkish get-up\""),
      planDiff(base, base.copy(blocks = listOf(changed))),
    )
  }

  @Test
  fun `changed new exercise fields are reported when the name stays the same`() {
    val proposed =
      NewExercise(
        name = "Turkish get-up",
        pattern = MovementPattern.Core,
        equipment = listOf(Equipment.Kettlebell),
        description = "Get up with the kettlebell.",
      )
    val before = withItem(item.copy(exerciseId = null, newExercise = proposed))
    val patternChanged = proposed.copy(pattern = MovementPattern.Mobility)
    val equipmentChanged = proposed.copy(equipment = listOf(Equipment.Dumbbell))
    val descriptionChanged = proposed.copy(description = "Get up slowly.")
    val renamed = proposed.copy(name = "Get-up")

    assertEquals(
      listOf("blocks[0].items[0].newExercise changed"),
      planDiff(before, withItem(item.copy(exerciseId = null, newExercise = patternChanged))),
    )
    assertEquals(
      listOf("blocks[0].items[0].newExercise changed"),
      planDiff(before, withItem(item.copy(exerciseId = null, newExercise = equipmentChanged))),
    )
    assertEquals(
      listOf("blocks[0].items[0].newExercise changed"),
      planDiff(before, withItem(item.copy(exerciseId = null, newExercise = descriptionChanged))),
    )
    assertEquals(
      listOf("""blocks[0].items[0]: new:"Turkish get-up" -> new:"Get-up""""),
      planDiff(before, withItem(item.copy(exerciseId = null, newExercise = renamed))),
    )
    assertEquals(emptyList(), planDiff(before, before.copy()))
  }

  @Test
  fun `item dosage fields follow declaration order`() {
    val changed =
      item.copy(sets = 4, reps = 3, timeSec = 45, distanceM = 500, calories = 10, restSec = 90)

    assertEquals(
      listOf(
        "blocks[0].items[0].sets: 3 -> 4",
        "blocks[0].items[0].reps: 5 -> 3",
        "blocks[0].items[0].timeSec: null -> 45",
        "blocks[0].items[0].distanceM: null -> 500",
        "blocks[0].items[0].calories: null -> 10",
        "blocks[0].items[0].restSec: 120 -> 90",
      ),
      planDiff(base, withItem(changed)),
    )
  }

  @Test
  fun `load renders compact numbers and all variants`() {
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> rpe 7"),
      planDiff(base, withItem(item.copy(load = Load(null, 7.0, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> 62.5kg"),
      planDiff(base, withItem(item.copy(load = Load(62.5, null, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> 60kg+rpe 7+75%1rm"),
      planDiff(base, withItem(item.copy(load = Load(60.0, 7.0, 75.0)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> none"),
      planDiff(base, withItem(item.copy(load = null))),
    )
  }

  @Test
  fun `empty and missing loads produce no diff line`() {
    val empty = withItem(item.copy(load = Load(null, null, null)))
    val missing = withItem(item.copy(load = null))

    assertEquals(emptyList(), planDiff(missing, empty))
    assertEquals(emptyList(), planDiff(empty, missing))
    assertEquals(
      listOf("blocks[0].items[0].load: none -> 60kg"),
      planDiff(empty, base),
    )
  }

  @Test
  fun `non finite load numbers are rendered without throwing`() {
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> NaNkg"),
      planDiff(base, withItem(item.copy(load = Load(Double.NaN, null, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> Infinitykg"),
      planDiff(base, withItem(item.copy(load = Load(Double.POSITIVE_INFINITY, null, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> -Infinitykg"),
      planDiff(base, withItem(item.copy(load = Load(Double.NEGATIVE_INFINITY, null, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> rpe NaN"),
      planDiff(base, withItem(item.copy(load = Load(null, Double.NaN, null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0].load: 60kg -> NaN%1rm"),
      planDiff(base, withItem(item.copy(load = Load(null, null, Double.NaN)))),
    )
  }

  @Test
  fun `lines keep plan block and item order`() {
    val secondItem = item.copy(exerciseId = "dumbbell_bench_press")
    val secondBlock =
      block.copy(kind = BlockKind.Metcon, format = BlockFormat.Amrap, items = listOf(item))
    val before =
      base.copy(blocks = listOf(block.copy(items = listOf(item, secondItem)), secondBlock))
    val changedFirst =
      block.copy(
        format = BlockFormat.Emom,
        timer = block.timer.copy(durationSec = 600),
        note = "Watch form.",
        items = listOf(item.copy(reps = 3, load = Load(null, 8.0, null), note = "Slow down.")),
      )
    val added =
      block.copy(kind = BlockKind.Mobility, format = BlockFormat.Flow, items = listOf(item))
    val after = base.copy(title = "After", blocks = listOf(changedFirst, secondBlock, added))

    assertEquals(
      listOf(
        """title: "Base" -> "After"""",
        "blocks[0].format: sets -> emom",
        "blocks[0].timer.durationSec: null -> 600",
        "blocks[0].note changed",
        "blocks[0].items[0].reps: 5 -> 3",
        "blocks[0].items[0].load: 60kg -> rpe 8",
        "blocks[0].items[0].note changed",
        "blocks[0].items[1] removed: dumbbell_bench_press",
        "blocks[2] added: mobility flow (1 items)",
      ),
      planDiff(before, after),
    )
  }

  private fun withItem(replacement: Item): WorkoutPlan =
    base.copy(blocks = listOf(block.copy(items = listOf(replacement))))
}
