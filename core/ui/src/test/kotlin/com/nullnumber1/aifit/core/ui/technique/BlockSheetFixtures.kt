package com.nullnumber1.aifit.core.ui.technique

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load

/** Longest name in catalog/i18n/ru.json (iron_crosses_stretch), 73 characters. */
internal const val LONGEST_RU_EXERCISE =
  "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"

internal fun sheetExercise(
  name: String,
  sets: Int? = 3,
  load: Load? = null,
  note: String? = null,
  steps: List<String> = emptyList(),
) =
  BlockSheetExercise(
    TechniqueContent(name, emptyList(), steps),
    Item("synthetic", null, sets, 8, null, null, null, load, null, note),
  )

internal fun sheetTarget(vararg exercises: BlockSheetExercise) =
  BlockSheetTarget(BlockKind.Strength, BlockFormat.Sets, exercises.toList())
