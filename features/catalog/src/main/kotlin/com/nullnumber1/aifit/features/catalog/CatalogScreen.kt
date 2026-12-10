package com.nullnumber1.aifit.features.catalog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.list.CatalogContent
import com.nullnumber1.aifit.features.catalog.list.CatalogFilter
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.ExerciseRowUi
import com.nullnumber1.aifit.features.catalog.list.SuggestionUi

/** Navigation entry point: sample content until the host supplies real state and callbacks. */
@Composable
fun CatalogScreen(modifier: Modifier = Modifier) {
  CatalogContent(sampleCatalogContent(), {}, {}, {}, {}, {}, {}, {}, modifier)
}

/** Synthetic rows and one proposal for the route, previews and screenshots. */
internal fun sampleCatalogContent(): CatalogUiState.Content {
  val rows =
    listOf(
      row("back_squat", "Back squat", MovementPattern.Squat, Equipment.Barbell),
      row("goblet_squat", "Goblet squat", MovementPattern.Squat, Equipment.Dumbbell),
      row("ring_dip", "Ring dip", MovementPattern.PushVertical, Equipment.Rings, available = false),
      row("bear_crawl", "Bear crawl", MovementPattern.Carry, Equipment.Bodyweight, custom = true),
    )
  return CatalogUiState.Content(
    filter = CatalogFilter(),
    rows = rows,
    suggestions =
      listOf(
        SuggestionUi(
          "workout-1",
          1,
          0,
          "Bird dog",
          MovementPattern.Core,
          listOf(Equipment.Bodyweight),
          "Opposite arm and leg reach, slow and controlled.",
        ),
      ),
    confirming = emptySet(),
    patternCounts =
      MovementPattern.entries.associateWith { pattern -> rows.count { it.pattern == pattern } },
    equipmentCounts =
      Equipment.entries.associateWith { item -> rows.count { item in it.equipment } },
  )
}

private fun row(
  id: String,
  name: String,
  pattern: MovementPattern,
  vararg equipment: Equipment,
  custom: Boolean = false,
  available: Boolean = true,
) = ExerciseRowUi(id, name, pattern, equipment.toList(), custom, available)

@Preview
@Composable
private fun CatalogScreenPreview() {
  AppTheme { CatalogScreen() }
}
