package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/**
 * Connected choice group shared by check-in and summary (DESIGN.md: "ButtonGroup with shape
 * morph"). Options get equal width, and the checked one morphs into the connected checked shape on
 * both screens. The checked state uses `primary` with an `onPrimary` checkmark, never an inverse
 * fill.
 *
 * Pass [onDeselect] for optional fields: tapping the checked option then reports a cleared choice.
 *
 * When the labels do not fit in equal shares of the width (narrow screen, large font), options keep
 * their natural width and the ones that do not fit move into the group's overflow menu instead of
 * being clipped. Pass `allowOverflow = false` to keep every option inline, as the island rows do;
 * such a row splits the width by natural label width when equal shares would clip a long label and
 * wraps a label that still does not fit onto further lines instead of clipping it. Every button
 * grows to the tallest label so the connected shapes stay aligned.
 *
 * The container is a selectable group and each option is a radio button with an explicit `selected`
 * state, so screen readers announce mutually exclusive choices instead of checkboxes.
 *
 * Unchecked options use `surfaceContainer`/`onSurface` by default. Island rows pass
 * `surfaceContainerHighest`/`onSurface` so their segments stay distinct from the island's
 * `surfaceContainer` background; the checked option always uses `primary`/`onPrimary`.
 *
 * A checked option spends part of its content width on the checkmark. Island rows pass a wider
 * [checkedContentPadding] and start-align a checked wrapped label, so its last line clears the
 * rounded end of the connected shape at large font scales; the extra width is reserved for every
 * option, so widths do not jump when the choice changes.
 */
@Composable
fun <T> ChoiceButtonGroup(
  options: List<T>,
  selected: T?,
  optionLabel: @Composable (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  onDeselect: (() -> Unit)? = null,
  optionDescription: @Composable (T) -> String? = { null },
  allowOverflow: Boolean = true,
  unselectedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
  unselectedContentColor: Color = MaterialTheme.colorScheme.onSurface,
  checkedContentPadding: Dp = AppTheme.spacing.xs,
) {
  val labels = options.map { optionLabel(it) }
  val descriptions = options.map { optionDescription(it) }
  val textStyle = MaterialTheme.typography.labelLarge
  val textMeasurer = rememberTextMeasurer()
  val contentPadding = AppTheme.spacing.xs
  val checkWidth = AppTheme.sizes.choiceCheck + AppTheme.spacing.xxs
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    // Every option reserves room for the check and the wider checked padding, so widths do not
    // jump when the choice changes.
    val overhead = checkWidth + contentPadding + checkedContentPadding
    val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (options.size - 1).coerceAtLeast(0)
    val singleLineWidths = labels.map { label ->
      textMeasurer.naturalLabelWidth(label, textStyle, density, wrap = false) + overhead
    }
    // Keep the single-line allocation while it fits. Only a row whose labels cannot all stay on
    // one line switches to the widest-word widths, so a wrapped label keeps every line instead
    // of being clipped by an equal share.
    val naturalWidths =
      if (
        allowOverflow ||
          singleLineWidths.fold(0.dp) { sum, width -> sum + width } + gaps <= maxWidth
      ) {
        singleLineWidths
      } else {
        labels.map { label ->
          textMeasurer.naturalLabelWidth(label, textStyle, density, wrap = true) + overhead
        }
      }
    val weights = choiceWeights(naturalWidths, gaps, maxWidth, allowOverflow)
    ButtonGroup(
      // Material 3 1.5 keeps the incoming minWidth when it measures a content-width item, so a
      // filled group of natural-width options fails with minWidth > maxWidth. Intrinsic height
      // gives every button the height of the tallest label, even when only one label wraps.
      modifier =
        (if (weights != null) Modifier.fillMaxWidth() else Modifier)
          .then(if (allowOverflow) Modifier else Modifier.height(IntrinsicSize.Min))
          .selectableGroup(),
      horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
      overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
    ) {
      options.forEachIndexed { index, option ->
        val isSelected = selected == option
        customItem(
          buttonGroupContent = {
            val description = descriptions[index]
            FilledTonalToggleButton(
              checked = isSelected,
              onCheckedChange = { checked ->
                if (checked) onSelect(option) else onDeselect?.invoke()
              },
              shapes = choiceShapes(index, options.size),
              colors = choiceColors(unselectedContainerColor, unselectedContentColor),
              contentPadding =
                PaddingValues(
                  start = contentPadding,
                  end = if (isSelected) checkedContentPadding else contentPadding,
                ),
              modifier =
                Modifier.then(if (weights != null) Modifier.weight(weights[index]) else Modifier)
                  .heightIn(min = AppTheme.sizes.touchTarget)
                  .semantics {
                    if (description != null) contentDescription = description
                    role = Role.RadioButton
                    this@semantics.selected = isSelected
                  },
            ) {
              if (isSelected) ChoiceCheck(withTrailingSpace = allowOverflow)
              var labelOverflowing by remember { mutableStateOf(false) }
              Text(
                text = labels[index],
                style = textStyle,
                maxLines = if (allowOverflow) 1 else Int.MAX_VALUE,
                softWrap = !allowOverflow,
                overflow = TextOverflow.Clip,
                textAlign = choiceTextAlign(allowOverflow, isSelected),
                onTextLayout = { labelOverflowing = it.hasVisualOverflow },
                modifier = Modifier.fadeOverflow(labelOverflowing, FadeOverflowOrientation.End),
              )
            }
          },
          menuContent = { menuState ->
            DropdownMenuItem(
              text = { Text(labels[index]) },
              onClick = {
                if (isSelected) onDeselect?.invoke() else onSelect(option)
                menuState.dismiss()
              },
              trailingIcon = {
                if (isSelected) Icon(imageVector = Icons.Default.Check, contentDescription = null)
              },
            )
          },
        )
      }
    }
  }
}

/**
 * Width weights for the options, or null when they keep their natural width (overflow allowed and
 * equal shares do not fit). Equal shares come first; an inline-only row whose labels fit side by
 * side but not in equal shares (one long label at a large font) splits the width by natural label
 * width so every line of a wrapped label fits.
 */
private fun choiceWeights(
  naturalWidths: List<Dp>,
  gaps: Dp,
  maxWidth: Dp,
  allowOverflow: Boolean,
): List<Float>? {
  val widest = naturalWidths.maxOrNull() ?: 0.dp
  val total = naturalWidths.fold(0.dp) { sum, width -> sum + width } + gaps
  return when {
    widest * naturalWidths.size + gaps <= maxWidth -> naturalWidths.map { 1f }
    allowOverflow -> null
    total <= maxWidth -> naturalWidths.map { it.value }
    else -> naturalWidths.map { 1f }
  }
}

/** Minimum width a label needs: its single line, or its widest word when it wraps. */
private fun TextMeasurer.naturalLabelWidth(
  label: String,
  style: TextStyle,
  density: Density,
  wrap: Boolean,
): Dp {
  val widthPx =
    if (wrap) {
      label.split(WHITESPACE).map { word -> measure(word, style).size.width }.maxOrNull() ?: 0
    } else {
      measure(label, style).size.width
    }
  return with(density) { widthPx.toDp() }
}

private val WHITESPACE = Regex("\\s+")

/**
 * Checkmark of the checked option. A wrapped island label starts right after it: an extra spacer
 * would push the last line into the rounded end of the connected shape.
 */
@Composable
private fun ChoiceCheck(withTrailingSpace: Boolean) {
  Icon(
    imageVector = Icons.Default.Check,
    contentDescription = null,
    modifier = Modifier.size(AppTheme.sizes.choiceCheck),
  )
  if (withTrailingSpace) Spacer(Modifier.width(AppTheme.spacing.xxs))
}

private fun choiceTextAlign(allowOverflow: Boolean, isSelected: Boolean): TextAlign =
  if (allowOverflow || isSelected) TextAlign.Start else TextAlign.Center

@Composable
private fun choiceShapes(index: Int, count: Int): ToggleButtonShapes {
  val checkedShape = ButtonGroupDefaults.connectedButtonCheckedShape
  return when {
    count == 1 ->
      ToggleButtonShapes(
        shape = checkedShape,
        pressedShape = ToggleButtonDefaults.pressedShape,
        checkedShape = checkedShape,
      )
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes(checkedShape = checkedShape)
    index == count - 1 ->
      ButtonGroupDefaults.connectedTrailingButtonShapes(checkedShape = checkedShape)
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes(checkedShape = checkedShape)
  }
}

@Composable
private fun choiceColors(
  unselectedContainerColor: Color,
  unselectedContentColor: Color,
) =
  FilledTonalToggleButtonDefaults.colors(
    containerColor = unselectedContainerColor,
    contentColor = unselectedContentColor,
    checkedContainerColor = MaterialTheme.colorScheme.primary,
    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
  )

@Preview(name = "Choice button group")
@Composable
private fun ChoiceButtonGroupPreview() {
  AppTheme {
    Surface {
      ChoiceButtonGroup(
        options = listOf("Easy", "OK", "Hard"),
        selected = "OK",
        optionLabel = { it },
        onSelect = {},
        onDeselect = {},
      )
    }
  }
}
