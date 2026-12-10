package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.math.BigDecimal
import kotlinx.serialization.serializer

/**
 * A readable "before -> after" account of two versions of a plan (F6, F13): the AI sees these lines
 * in history, the owner sees them in the workout card.
 *
 * The order is fixed by the plan-diff contract (ticket #55), not by declaration order: plan fields
 * (`title`, `estimatedMinutes`, `rationale`), then blocks and their items by index, each with its
 * own fixed field order. Enum values are their `@SerialName` values, as in the stored JSON. A
 * missing load and a [Load] with no components are both "none" and produce no line. Equal plans
 * produce no lines.
 */
fun planDiff(before: WorkoutPlan, after: WorkoutPlan): List<String> = buildList {
  if (before.title != after.title) add("""title: "${before.title}" -> "${after.title}"""")
  if (before.estimatedMinutes != after.estimatedMinutes) {
    add("estimatedMinutes: ${before.estimatedMinutes} -> ${after.estimatedMinutes}")
  }
  if (before.rationale != after.rationale) add("rationale changed")

  repeat(maxOf(before.blocks.size, after.blocks.size)) { b ->
    val old = before.blocks.getOrNull(b)
    val new = after.blocks.getOrNull(b)
    when {
      old == null && new != null ->
        add(
          "blocks[$b] added: ${serialName(new.kind)} ${serialName(new.format)} " +
            "(${new.items.size} items)",
        )
      new == null && old != null ->
        add("blocks[$b] removed: ${serialName(old.kind)} ${serialName(old.format)}")
      old != null && new != null -> addAll(blockDiff(b, old, new))
    }
  }
}

private fun blockDiff(b: Int, old: Block, new: Block): List<String> = buildList {
  if (old.kind != new.kind) {
    add("blocks[$b].kind: ${serialName(old.kind)} -> ${serialName(new.kind)}")
  }
  if (old.format != new.format) {
    add("blocks[$b].format: ${serialName(old.format)} -> ${serialName(new.format)}")
  }
  addAll(timerDiff(b, old.timer, new.timer))
  if (old.note != new.note) add("blocks[$b].note changed")

  repeat(maxOf(old.items.size, new.items.size)) { i ->
    val oldItem = old.items.getOrNull(i)
    val newItem = new.items.getOrNull(i)
    when {
      oldItem == null && newItem != null -> add("blocks[$b].items[$i] added: ${exercise(newItem)}")
      newItem == null && oldItem != null ->
        add("blocks[$b].items[$i] removed: ${exercise(oldItem)}")
      oldItem != null && newItem != null -> addAll(itemDiff(b, i, oldItem, newItem))
    }
  }
}

private fun timerDiff(b: Int, old: TimerSpec, new: TimerSpec): List<String> = buildList {
  changedInt("blocks[$b].timer.durationSec", old.durationSec, new.durationSec)?.let(::add)
  changedInt("blocks[$b].timer.timeCapSec", old.timeCapSec, new.timeCapSec)?.let(::add)
  changedInt("blocks[$b].timer.intervalSec", old.intervalSec, new.intervalSec)?.let(::add)
  changedInt("blocks[$b].timer.workSec", old.workSec, new.workSec)?.let(::add)
  changedInt("blocks[$b].timer.restSec", old.restSec, new.restSec)?.let(::add)
  changedInt("blocks[$b].timer.rounds", old.rounds, new.rounds)?.let(::add)
}

private fun itemDiff(b: Int, i: Int, old: Item, new: Item): List<String> = buildList {
  val at = "blocks[$b].items[$i]"
  if (exercise(old) != exercise(new)) add("$at: ${exercise(old)} -> ${exercise(new)}")
  val oldNew = old.newExercise
  val newNew = new.newExercise
  if (oldNew != null && newNew != null && oldNew.name == newNew.name) {
    if (oldNew != newNew) add("$at.newExercise changed")
  }
  changedInt("$at.sets", old.sets, new.sets)?.let(::add)
  changedInt("$at.reps", old.reps, new.reps)?.let(::add)
  changedInt("$at.timeSec", old.timeSec, new.timeSec)?.let(::add)
  changedInt("$at.distanceM", old.distanceM, new.distanceM)?.let(::add)
  changedInt("$at.calories", old.calories, new.calories)?.let(::add)
  changedInt("$at.restSec", old.restSec, new.restSec)?.let(::add)
  if (load(old.load) != load(new.load)) {
    add("$at.load: ${load(old.load)} -> ${load(new.load)}")
  }
  if (old.note != new.note) add("$at.note changed")
}

private fun changedInt(path: String, old: Int?, new: Int?): String? =
  if (old == new) null else "$path: ${old ?: "null"} -> ${new ?: "null"}"

private fun exercise(item: Item): String =
  item.exerciseId ?: item.newExercise?.let { "new:\"${it.name}\"" } ?: "none"

private fun load(value: Load?): String {
  if (value == null) return "none"
  val parts = buildList {
    value.kg?.let { add("${number(it)}kg") }
    value.rpe?.let { add("rpe ${number(it)}") }
    value.percent1rm?.let { add("${number(it)}%1rm") }
  }
  return if (parts.isEmpty()) "none" else parts.joinToString("+")
}

private fun number(value: Double): String =
  if (value.isNaN() || value.isInfinite()) {
    value.toString()
  } else {
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
  }

private inline fun <reified T : Enum<T>> serialName(value: T): String =
  serializer<T>().descriptor.getElementName(value.ordinal)

/** A dose field of an item that can change in an edit; the names match [Item]'s properties. */
enum class DoseField {
  Sets,
  Reps,
  TimeSec,
  DistanceM,
  Calories,
  RestSec,
}

/**
 * One structural difference between two versions of a plan. Unlike [planDiff], these values carry
 * the models a screen needs to render names, units and icons instead of a pre-glued line. A block
 * edit is one [BlockChanged] whatever changed inside the block; a plan-level edit is one
 * [PlanTextChanged].
 */
sealed interface PlanChange {
  data class ExerciseSwapped(val block: Int, val item: Int, val from: Item, val to: Item) :
    PlanChange

  data class ItemAdded(val block: Int, val item: Int, val added: Item) : PlanChange

  data class ItemRemoved(val block: Int, val item: Int, val removed: Item) : PlanChange

  /** A note or a proposed-exercise field changed while the exercise itself stayed the same. */
  data class ItemChanged(val block: Int, val item: Int, val exercise: Item) : PlanChange

  data class DoseChanged(
    val block: Int,
    val item: Int,
    val field: DoseField,
    val from: Int?,
    val to: Int?,
    val exercise: Item,
  ) : PlanChange

  data class LoadChanged(
    val block: Int,
    val item: Int,
    val from: Load?,
    val to: Load?,
    val exercise: Item,
  ) : PlanChange

  data class BlockAdded(val block: Int, val added: Block) : PlanChange

  data class BlockRemoved(val block: Int, val removed: Block) : PlanChange

  /** [after] is the whole new block: kind, format, timer or note changed. */
  data class BlockChanged(val block: Int, val after: Block) : PlanChange

  data object PlanTextChanged : PlanChange
}

/**
 * Structural counterpart of [planDiff] with the same traversal order and equality rules: plan text,
 * blocks by index, then items by index. Each item's fields are ordered as in the diff lines. A
 * missing load and an empty [Load] are both "none" and produce no change. Equal plans produce no
 * changes.
 */
fun planChanges(before: WorkoutPlan, after: WorkoutPlan): List<PlanChange> = buildList {
  if (
    before.title != after.title ||
      before.estimatedMinutes != after.estimatedMinutes ||
      before.rationale != after.rationale
  ) {
    add(PlanChange.PlanTextChanged)
  }
  repeat(maxOf(before.blocks.size, after.blocks.size)) { b ->
    val old = before.blocks.getOrNull(b)
    val new = after.blocks.getOrNull(b)
    when {
      old == null && new != null -> add(PlanChange.BlockAdded(b, new))
      new == null && old != null -> add(PlanChange.BlockRemoved(b, old))
      old != null && new != null -> addAll(blockChanges(b, old, new))
    }
  }
}

private fun blockChanges(b: Int, old: Block, new: Block): List<PlanChange> = buildList {
  // Items have their own changes; the remaining fields are one block edit.
  if (old.copy(items = emptyList()) != new.copy(items = emptyList())) {
    add(PlanChange.BlockChanged(b, new))
  }
  repeat(maxOf(old.items.size, new.items.size)) { i ->
    val oldItem = old.items.getOrNull(i)
    val newItem = new.items.getOrNull(i)
    when {
      oldItem == null && newItem != null -> add(PlanChange.ItemAdded(b, i, newItem))
      newItem == null && oldItem != null -> add(PlanChange.ItemRemoved(b, i, oldItem))
      oldItem != null && newItem != null -> addAll(itemChanges(b, i, oldItem, newItem))
    }
  }
}

private fun itemChanges(b: Int, i: Int, old: Item, new: Item): List<PlanChange> = buildList {
  if (exercise(old) != exercise(new)) add(PlanChange.ExerciseSwapped(b, i, old, new))
  val oldNew = old.newExercise
  val newNew = new.newExercise
  val proposedChanged =
    if (oldNew != null && newNew != null) {
      oldNew.name == newNew.name && oldNew != newNew
    } else {
      false
    }
  // One record per position even when both the proposal and the note changed.
  if (proposedChanged) add(PlanChange.ItemChanged(b, i, new))
  changedDose(b, i, DoseField.Sets, old.sets, new.sets, new)
  changedDose(b, i, DoseField.Reps, old.reps, new.reps, new)
  changedDose(b, i, DoseField.TimeSec, old.timeSec, new.timeSec, new)
  changedDose(b, i, DoseField.DistanceM, old.distanceM, new.distanceM, new)
  changedDose(b, i, DoseField.Calories, old.calories, new.calories, new)
  changedDose(b, i, DoseField.RestSec, old.restSec, new.restSec, new)
  if (load(old.load) != load(new.load)) {
    add(PlanChange.LoadChanged(b, i, old.load, new.load, new))
  }
  if (!proposedChanged && old.note != new.note) add(PlanChange.ItemChanged(b, i, new))
}

private fun MutableList<PlanChange>.changedDose(
  b: Int,
  i: Int,
  field: DoseField,
  old: Int?,
  new: Int?,
  exercise: Item,
) {
  if (old != new) add(PlanChange.DoseChanged(b, i, field, old, new, exercise))
}
