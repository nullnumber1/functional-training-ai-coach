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

class PlanChangesTest {
  private val base = samplePlan("Base")
  private val block = base.blocks[0]
  private val item = block.items[0]

  @Test
  fun `equal plans and plan fields`() {
    assertEquals(emptyList(), planChanges(base, base.copy()))
    assertEquals(
      listOf(PlanChange.PlanTextChanged),
      planChanges(base, base.copy(title = "After", estimatedMinutes = 45, rationale = "Another.")),
    )
  }

  @Test
  fun `blocks are added removed or changed as one record`() {
    val extra =
      block.copy(kind = BlockKind.Metcon, format = BlockFormat.ForTime, items = listOf(item, item))
    val withExtra = base.copy(blocks = base.blocks + extra)
    assertEquals(listOf(PlanChange.BlockAdded(1, extra)), planChanges(base, withExtra))
    assertEquals(listOf(PlanChange.BlockRemoved(1, extra)), planChanges(withExtra, base))

    val changed =
      block.copy(
        kind = BlockKind.Metcon,
        format = BlockFormat.Amrap,
        timer = block.timer.copy(durationSec = 720, rounds = 4),
        note = "Keep the pace.",
      )
    assertEquals(
      listOf(PlanChange.BlockChanged(0, changed)),
      planChanges(base, base.copy(blocks = listOf(changed))),
    )
  }

  @Test
  fun `swapped exercise and dose keep the planDiff contract`() {
    val before = withItem(item.copy(exerciseId = "bench_press", sets = 3))
    val after = withItem(item.copy(exerciseId = "push_up", sets = 2))
    val oldItem = before.blocks[0].items[0]
    val newItem = after.blocks[0].items[0]

    assertEquals(
      listOf(
        PlanChange.ExerciseSwapped(0, 0, oldItem, newItem),
        PlanChange.DoseChanged(0, 0, DoseField.Sets, 3, 2, newItem),
      ),
      planChanges(before, after),
    )
    assertEquals(
      listOf(
        "blocks[0].items[0]: bench_press -> push_up",
        "blocks[0].items[0].sets: 3 -> 2",
      ),
      planDiff(before, after),
    )
  }

  @Test
  fun `items are added removed renamed and noted`() {
    val other = item.copy(exerciseId = "dumbbell_bench_press")
    val withExtra = base.copy(blocks = listOf(block.copy(items = listOf(other, item))))
    assertEquals(
      listOf(PlanChange.ExerciseSwapped(0, 0, item, other), PlanChange.ItemAdded(0, 1, item)),
      planChanges(base, withExtra),
    )
    assertEquals(
      listOf(PlanChange.ExerciseSwapped(0, 0, other, item), PlanChange.ItemRemoved(0, 1, item)),
      planChanges(withExtra, base),
    )

    val proposed =
      NewExercise(
        "Turkish get-up",
        MovementPattern.Core,
        listOf(Equipment.Kettlebell),
        "Get up with the kettlebell.",
      )
    val before = withItem(item.copy(exerciseId = null, newExercise = proposed))
    val renamed =
      withItem(item.copy(exerciseId = null, newExercise = proposed.copy(name = "Get-up")))
    val edited =
      withItem(
        item.copy(
          exerciseId = null,
          newExercise = proposed.copy(pattern = MovementPattern.Mobility),
        ),
      )
    assertEquals(
      listOf(
        PlanChange.ExerciseSwapped(0, 0, before.blocks[0].items[0], renamed.blocks[0].items[0]),
      ),
      planChanges(before, renamed),
    )
    assertEquals(
      listOf(PlanChange.ItemChanged(0, 0, edited.blocks[0].items[0])),
      planChanges(before, edited),
    )
    val editedWithNote =
      withItem(
        item.copy(
          exerciseId = null,
          newExercise = proposed.copy(pattern = MovementPattern.Mobility),
          note = "Slow down.",
        ),
      )
    assertEquals(
      listOf(PlanChange.ItemChanged(0, 0, editedWithNote.blocks[0].items[0])),
      planChanges(before, editedWithNote),
    )
    assertEquals(
      listOf(
        PlanChange.ItemChanged(0, 0, withItem(item.copy(note = "Slow down.")).blocks[0].items[0]),
      ),
      planChanges(base, withItem(item.copy(note = "Slow down."))),
    )
  }

  @Test
  fun `dose fields keep order and loads compare as rendered`() {
    val changed =
      item.copy(sets = 4, reps = 3, timeSec = 45, distanceM = 500, calories = 10, restSec = 90)
    assertEquals(
      listOf(
        PlanChange.DoseChanged(0, 0, DoseField.Sets, 3, 4, changed),
        PlanChange.DoseChanged(0, 0, DoseField.Reps, 5, 3, changed),
        PlanChange.DoseChanged(0, 0, DoseField.TimeSec, null, 45, changed),
        PlanChange.DoseChanged(0, 0, DoseField.DistanceM, null, 500, changed),
        PlanChange.DoseChanged(0, 0, DoseField.Calories, null, 10, changed),
        PlanChange.DoseChanged(0, 0, DoseField.RestSec, 120, 90, changed),
      ),
      planChanges(base, withItem(changed)),
    )
    val empty = withItem(item.copy(load = Load(null, null, null)))
    val missing = withItem(item.copy(load = null))
    assertEquals(emptyList(), planChanges(missing, empty))
    assertEquals(
      listOf(PlanChange.LoadChanged(0, 0, empty.blocks[0].items[0].load, item.load, item)),
      planChanges(empty, base),
    )
    val nan = withItem(item.copy(load = Load(Double.NaN, null, null)))
    assertEquals(emptyList(), planChanges(nan, nan.copy()))
  }

  @Test
  fun `changes keep plan block and item order`() {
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
    val changedItem = changedFirst.items[0]

    assertEquals(
      listOf(
        PlanChange.PlanTextChanged,
        PlanChange.BlockChanged(0, changedFirst),
        PlanChange.DoseChanged(0, 0, DoseField.Reps, 5, 3, changedItem),
        PlanChange.LoadChanged(0, 0, item.load, Load(null, 8.0, null), changedItem),
        PlanChange.ItemChanged(0, 0, changedItem),
        PlanChange.ItemRemoved(0, 1, secondItem),
        PlanChange.BlockAdded(2, added),
      ),
      planChanges(before, after),
    )
  }

  private fun withItem(replacement: Item): WorkoutPlan =
    base.copy(blocks = listOf(block.copy(items = listOf(replacement))))
}
