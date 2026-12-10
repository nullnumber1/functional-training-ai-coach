package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec

/** One position of a block as shown on the preview and the run screen. */
data class ItemUi(
  val index: Int,
  val name: String,
  val item: Item,
  /** True for a NewExercise the owner has not added to the catalog yet (F5). */
  val suggestion: Boolean,
  /** English name shown as a second line when [name] is the localized catalog name. */
  val nameEnglish: String? = null,
)

/** One block of a plan with its editing state (F6). Indices are zero-based, as in facts. */
data class BlockUi(
  val index: Int,
  val kind: BlockKind,
  val format: BlockFormat,
  val timer: TimerSpec,
  val items: List<ItemUi>,
  val note: String?,
  val completed: Boolean,
  val locked: Boolean,
)
