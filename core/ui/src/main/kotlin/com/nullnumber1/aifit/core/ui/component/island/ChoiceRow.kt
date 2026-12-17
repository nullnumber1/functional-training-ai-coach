package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroup
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Island row with a headline above a single-choice group. Buttons, shapes, checked state and
 * radio-button semantics all live in [ChoiceButtonGroup]; this row only adds the island padding.
 */
@Composable
fun <T> ChoiceRow(
  headline: String,
  options: List<T>,
  selected: T?,
  optionLabel: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  wrapWhenCrowded: Boolean = false,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    Text(text = headline, style = MaterialTheme.typography.bodyLarge)
    ChoiceButtonGroup(
      options = options,
      selected = selected,
      optionLabel = optionLabel,
      onSelect = onSelect,
      allowOverflow = false,
      unselectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      unselectedContentColor = MaterialTheme.colorScheme.onSurface,
      wrapWhenCrowded = wrapWhenCrowded,
    )
  }
}

@Preview(name = "Choice row")
@Composable
private fun ChoiceRowPreview() {
  AppTheme {
    Surface {
      ChoiceRow(
        headline = "Format",
        options = listOf("Sets", "AMRAP", "EMOM"),
        selected = "Sets",
        optionLabel = { it },
        onSelect = {},
      )
    }
  }
}

/** Design-time sample for the wrapped labels at double font scale; also captured by a shot test. */
@Preview(name = "Choice row, long labels at double font scale")
@Composable
internal fun ChoiceRowLongLabelsFontScale2Preview() {
  val density = LocalDensity.current.density
  CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
    AppTheme {
      Surface {
        ChoiceRow(
          headline = "Training frequency",
          options = listOf("1 per week", "2 per week", "3 per week"),
          selected = "2 per week",
          optionLabel = { it },
          onSelect = {},
        )
      }
    }
  }
}

/** Design-time sample of the inventory row with its long label checked at double font scale. */
@Preview(name = "Choice row, checked last label at double font scale")
@Composable
internal fun ChoiceRowCheckedLastFontScale2Preview() {
  val density = LocalDensity.current.density
  CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
    AppTheme {
      Surface {
        ChoiceRow(
          headline = stringResource(R.string.label_equipment_barbell),
          options = EquipmentStatus.entries,
          selected = EquipmentStatus.Unverified,
          optionLabel = { stringResource(it.labelRes()) },
          onSelect = {},
          modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
        )
      }
    }
  }
}
