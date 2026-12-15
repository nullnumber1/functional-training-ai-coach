package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import com.nullnumber1.aifit.features.settings.PaletteUi
import com.nullnumber1.aifit.features.settings.R

/** Secondary choice for the seed palette, so it opens as a bottom sheet. */
@Composable
fun PaletteSheet(
  palette: PaletteUi,
  onPalette: (PaletteUi) -> Unit,
  onDismiss: () -> Unit,
) {
  AppModalBottomSheet(onDismissRequest = onDismiss) { PaletteSheetContent(palette, onPalette) }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun PaletteSheetContent(palette: PaletteUi, onPalette: (PaletteUi) -> Unit) {
  SheetBody(stringResource(R.string.settings_sheet_palette_title)) {
    IslandGroup(title = null) {
      PaletteUi.entries.forEach { option ->
        row(key = option) {
          val selected = option == palette
          IslandRow(
            headline = stringResource(option.labelRes()),
            headlineStyle =
              MaterialTheme.typography.bodyLarge.copy(
                color =
                  if (selected) MaterialTheme.colorScheme.onPrimary
                  else MaterialTheme.colorScheme.onSurface,
              ),
            modifier =
              if (selected) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier,
            leadingContent = { PaletteSwatch(option, selected = selected) },
            onClick = { onPalette(option) },
          )
        }
      }
    }
  }
}

/**
 * Circle made of four quarters: primary, secondary, tertiary and a neutral container. The selected
 * option also carries a check in a `MaterialShapes` figure, as in DESIGN.md.
 */
@Composable
internal fun PaletteSwatch(
  palette: PaletteUi,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  size: Dp = AppTheme.sizes.shapedIcon,
) {
  val current = MaterialTheme.colorScheme
  val dark = current.surface.luminance() < SURFACE_LUMINANCE_MIDPOINT
  val roles =
    remember(palette, dark) {
      if (palette == PaletteUi.Dynamic) current
      else
        AppPalette.entries
          .firstOrNull { it.name == palette.name }
          ?.let { paletteColorScheme(it, dark) } ?: current
    }
  Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(modifier = Modifier.size(size)) {
      drawArc(roles.surfaceContainerHighest, 180f, 90f, true)
      drawArc(roles.primary, -90f, 90f, true)
      drawArc(roles.secondary, 0f, 90f, true)
      drawArc(roles.tertiary, 90f, 90f, true)
    }
    if (selected) {
      Box(
        modifier =
          Modifier.size(AppTheme.sizes.choiceCheck)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(AppTheme.sizes.choiceCheck * CHECK_GLYPH_FRACTION),
        )
      }
    }
  }
}

internal fun PaletteUi.setting(): PaletteSetting? =
  when (this) {
    PaletteUi.Dynamic -> null
    else -> PaletteSetting.entries.first { it.name == name }
  }

internal fun PaletteUi.labelRes(): Int =
  when (this) {
    PaletteUi.Classic -> R.string.settings_palette_classic
    PaletteUi.Ember -> R.string.settings_palette_ember
    PaletteUi.Ocean -> R.string.settings_palette_ocean
    PaletteUi.Teal -> R.string.settings_palette_teal
    PaletteUi.Forest -> R.string.settings_palette_forest
    PaletteUi.Violet -> R.string.settings_palette_violet
    PaletteUi.Rose -> R.string.settings_palette_rose
    PaletteUi.Neon -> R.string.settings_palette_neon
    PaletteUi.Dynamic -> R.string.settings_palette_dynamic
  }

private const val SURFACE_LUMINANCE_MIDPOINT = 0.5f
private const val CHECK_GLYPH_FRACTION = 0.7f

@Preview(name = "Palette sheet")
@Composable
private fun PaletteSheetPreview() {
  AppTheme { PaletteSheet(PaletteUi.Ocean, {}, {}) }
}
