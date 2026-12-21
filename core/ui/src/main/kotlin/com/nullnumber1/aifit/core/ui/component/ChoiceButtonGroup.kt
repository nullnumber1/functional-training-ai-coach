package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import com.nullnumber1.aifit.core.ui.component.island.segmentedShape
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
 * A checked inline-only label that wraps keeps an extra [AppTheme.spacing.s] free at its end and
 * starts its lines right after the checkmark: the check already takes part of the width, and a
 * centred last line would run into the rounded end of the connected shape. Labels that fit on one
 * line are laid out as before.
 *
 * With [wrapWhenCrowded] and `allowOverflow = false`, an inline-only group whose widest words no
 * longer fit side by side wraps its options as content-sized buttons in a `FlowRow` instead of
 * breaking inside a word.
 *
 * Pass `stackWhenCrowded = true` with `allowOverflow = false` when user-entered labels can be wider
 * than a shared row (e.g. place names): when the widest words cannot fit side by side, the options
 * stack into a vertical segmented column so every button keeps the full width instead of splitting
 * short labels inside a word.
 *
 * With [wrappedCheckOnOwnLine] and `wrapWhenCrowded`, the checkmark of the selected option moves to
 * its own line above the label in the wrapped layout only when the label does not fit next to it. A
 * checked label that wraps then keeps the full button width on every line instead of being split
 * next to the checkmark; one that fits keeps the checkmark in its row, with the same alignment as
 * the unchecked labels.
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
  wrapWhenCrowded: Boolean = false,
  stackWhenCrowded: Boolean = false,
  wrappedCheckOnOwnLine: Boolean = false,
) {
  val labels = options.map { optionLabel(it) }
  val descriptions = options.map { optionDescription(it) }
  val textStyle = MaterialTheme.typography.labelLarge
  val textMeasurer = rememberTextMeasurer()
  val horizontalPadding = AppTheme.spacing.s
  val verticalPadding = AppTheme.spacing.xs
  val checkWidth = AppTheme.sizes.choiceCheck + AppTheme.spacing.xxs
  // A checked label that wraps also reserves the end gap (see wrappedEndGap and CheckedEndGap);
  // include it in the measured width so its widest word is not cut in two by the rounded cap.
  val wrappedCheckWidth = checkWidth + AppTheme.spacing.s + AppTheme.spacing.xs
  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val density = LocalDensity.current
    // Only the checked option carries a checkmark. Reserving its width for every option would
    // starve short labels once the content padding grows at a large font scale.
    val gaps = ButtonGroupDefaults.ConnectedSpaceBetween * (options.size - 1).coerceAtLeast(0)
    val naturalWidths =
      textMeasurer.choiceNaturalWidths(
        labels = labels,
        checked = options.map { it == selected },
        textStyle = textStyle,
        density = density,
        horizontalPadding = horizontalPadding,
        checkWidth = checkWidth,
        wrappedCheckWidth = wrappedCheckWidth,
        available = if (allowOverflow) Dp.Infinity else maxWidth - gaps,
      )
    val naturalTotal = naturalWidths.fold(0.dp) { sum, width -> sum + width } + gaps
    // The check moves above the label only when the label cannot share its line. A checked label
    // that fits keeps the default row layout and the alignment of the unchecked options.
    val selectedIndex = options.indexOfFirst { it == selected }
    val checkOnOwnLine =
      wrappedCheckOnOwnLine &&
        selectedIndex >= 0 &&
        textMeasurer.naturalLabelWidth(labels[selectedIndex], textStyle, density, wrap = false) +
          checkWidth > maxWidth - horizontalPadding * BOTH_SIDES
    when (
      choiceLayoutMode(
        stackWhenCrowded = stackWhenCrowded,
        wrapWhenCrowded = wrapWhenCrowded,
        allowOverflow = allowOverflow,
        optionCount = options.size,
        naturalTotal = naturalTotal,
        maxWidth = maxWidth,
      )
    ) {
      ChoiceLayoutMode.Stacked ->
        StackedChoiceButtons(
          options = options,
          labels = labels,
          descriptions = descriptions,
          selected = selected,
          textStyle = textStyle,
          horizontalPadding = horizontalPadding,
          verticalPadding = verticalPadding,
          unselectedContainerColor = unselectedContainerColor,
          unselectedContentColor = unselectedContentColor,
          onSelect = onSelect,
          onDeselect = onDeselect,
        )
      ChoiceLayoutMode.Wrapped ->
        WrappedChoiceFlow(
          options = options,
          labels = labels,
          descriptions = descriptions,
          selected = selected,
          textStyle = textStyle,
          horizontalPadding = horizontalPadding,
          verticalPadding = verticalPadding,
          unselectedContainerColor = unselectedContainerColor,
          unselectedContentColor = unselectedContentColor,
          onSelect = onSelect,
          onDeselect = onDeselect,
          checkOnOwnLine = checkOnOwnLine,
        )
      ChoiceLayoutMode.Inline ->
        InlineChoiceButtons(
          options = options,
          labels = labels,
          descriptions = descriptions,
          selected = selected,
          weights = choiceWeights(naturalWidths, gaps, maxWidth, allowOverflow),
          textStyle = textStyle,
          textMeasurer = textMeasurer,
          horizontalPadding = horizontalPadding,
          verticalPadding = verticalPadding,
          allowOverflow = allowOverflow,
          unselectedContainerColor = unselectedContainerColor,
          unselectedContentColor = unselectedContentColor,
          onSelect = onSelect,
          onDeselect = onDeselect,
        )
    }
  }
}

private enum class ChoiceLayoutMode {
  Inline,
  Stacked,
  Wrapped,
}

private fun choiceLayoutMode(
  stackWhenCrowded: Boolean,
  wrapWhenCrowded: Boolean,
  allowOverflow: Boolean,
  optionCount: Int,
  naturalTotal: Dp,
  maxWidth: Dp,
): ChoiceLayoutMode {
  val crowded = !allowOverflow && naturalTotal > maxWidth
  return when {
    crowded && stackWhenCrowded && optionCount > 1 -> ChoiceLayoutMode.Stacked
    crowded && wrapWhenCrowded -> ChoiceLayoutMode.Wrapped
    else -> ChoiceLayoutMode.Inline
  }
}

@Composable
private fun <T> InlineChoiceButtons(
  options: List<T>,
  labels: List<String>,
  descriptions: List<String?>,
  selected: T?,
  weights: List<Float>?,
  textStyle: TextStyle,
  textMeasurer: TextMeasurer,
  horizontalPadding: Dp,
  verticalPadding: Dp,
  allowOverflow: Boolean,
  unselectedContainerColor: Color,
  unselectedContentColor: Color,
  onSelect: (T) -> Unit,
  onDeselect: (() -> Unit)?,
) {
  ButtonGroup(
    // Material 3 1.5 keeps the incoming minWidth when it measures a content-width item, so a
    // filled group of natural-width options fails with minWidth > maxWidth. Intrinsic height
    // gives every button the height of the tallest label, even when only one label wraps.
    modifier = Modifier.choiceGroup(filled = weights != null, allowOverflow = allowOverflow),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    overflowIndicator = { menuState ->
      // An unshown indicator has no layout area; the key lets layout checks skip its empty node.
      // The explicit size keeps a shown indicator at the 48 dp touch target when space is tight.
      Box(Modifier.semantics { this[ButtonGroupOverflowSlot] = Unit }) {
        ButtonGroupDefaults.OverflowIndicator(
          menuState,
          modifier = Modifier.size(AppTheme.sizes.touchTarget),
        )
      }
    },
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
              PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
            modifier =
              Modifier.then(if (weights != null) Modifier.weight(weights[index]) else Modifier)
                .heightIn(min = AppTheme.sizes.touchTarget)
                .semantics {
                  // An option moved into the overflow menu stays composed with no layout area.
                  this[ButtonGroupOverflowSlot] = Unit
                  if (description != null) contentDescription = description
                  role = Role.RadioButton
                  this@semantics.selected = isSelected
                },
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                modifier =
                  Modifier.size(AppTheme.sizes.choiceCheck).testTag(ChoiceButtonGroupTags.CHECK),
              )
              Spacer(Modifier.width(AppTheme.spacing.xxs))
            }
            ChoiceLabel(labels[index], textStyle, textMeasurer, allowOverflow, isSelected)
            CheckedEndGap(isSelected && !allowOverflow)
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

@Composable
private fun <T> WrappedChoiceFlow(
  options: List<T>,
  labels: List<String>,
  descriptions: List<String?>,
  selected: T?,
  textStyle: TextStyle,
  horizontalPadding: Dp,
  verticalPadding: Dp,
  unselectedContainerColor: Color,
  unselectedContentColor: Color,
  onSelect: (T) -> Unit,
  onDeselect: (() -> Unit)?,
  checkOnOwnLine: Boolean,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth().selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    options.forEachIndexed { index, option ->
      val isSelected = selected == option
      val description = descriptions[index]
      FilledTonalToggleButton(
        checked = isSelected,
        onCheckedChange = { checked -> if (checked) onSelect(option) else onDeselect?.invoke() },
        colors = choiceColors(unselectedContainerColor, unselectedContentColor),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget).semantics {
            if (description != null) contentDescription = description
            role = Role.RadioButton
            this@semantics.selected = isSelected
          },
      ) {
        if (isSelected && checkOnOwnLine) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChoiceCheck()
            Text(text = labels[index], style = textStyle, textAlign = TextAlign.Center)
          }
        } else {
          if (isSelected) {
            ChoiceCheck()
            Spacer(Modifier.width(AppTheme.spacing.xxs))
          }
          Text(text = labels[index], style = textStyle)
        }
      }
    }
  }
}

@Composable
private fun ChoiceCheck() {
  Icon(
    imageVector = Icons.Default.Check,
    contentDescription = null,
    modifier = Modifier.size(AppTheme.sizes.choiceCheck).testTag(ChoiceButtonGroupTags.CHECK),
  )
}

/** Vertical segmented fallback when inline buttons cannot fit their widest words side by side. */
@Composable
private fun <T> StackedChoiceButtons(
  options: List<T>,
  labels: List<String>,
  descriptions: List<String?>,
  selected: T?,
  textStyle: TextStyle,
  horizontalPadding: Dp,
  verticalPadding: Dp,
  unselectedContainerColor: Color,
  unselectedContentColor: Color,
  onSelect: (T) -> Unit,
  onDeselect: (() -> Unit)?,
) {
  Column(
    modifier = Modifier.fillMaxWidth().selectableGroup(),
    verticalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    options.forEachIndexed { index, option ->
      val isSelected = selected == option
      val description = descriptions[index]
      val shape = segmentedShape(index, options.size)
      FilledTonalToggleButton(
        checked = isSelected,
        onCheckedChange = { checked -> if (checked) onSelect(option) else onDeselect?.invoke() },
        shapes =
          ToggleButtonShapes(
            shape = shape,
            pressedShape = ToggleButtonDefaults.pressedShape,
            checkedShape = shape,
          ),
        colors = choiceColors(unselectedContainerColor, unselectedContentColor),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = verticalPadding),
        // Stacked rows keep the extra room a double-size label needs, as the screens that used
        // their own stack before did, so a crowded group keeps its height at a large font.
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = AppTheme.sizes.touchTarget + AppTheme.spacing.xs)
            .semantics {
              if (description != null) contentDescription = description
              role = Role.RadioButton
              this@semantics.selected = isSelected
            },
      ) {
        if (isSelected) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            modifier =
              Modifier.size(AppTheme.sizes.choiceCheck).testTag(ChoiceButtonGroupTags.CHECK),
          )
          Spacer(Modifier.width(AppTheme.spacing.xxs))
        }
        Text(text = labels[index], style = textStyle, textAlign = TextAlign.Center)
      }
    }
  }
}

/**
 * Option widths that keep every label on one line. An inline-only row whose single-line labels do
 * not fit in [available] switches to the widest-word widths, so a wrapped label keeps every line
 * instead of being clipped by an equal share. Only the checked option reserves the checkmark.
 */
private fun TextMeasurer.choiceNaturalWidths(
  labels: List<String>,
  checked: List<Boolean>,
  textStyle: TextStyle,
  density: Density,
  horizontalPadding: Dp,
  checkWidth: Dp,
  wrappedCheckWidth: Dp,
  available: Dp,
): List<Dp> {
  fun widths(wrap: Boolean, check: Dp): List<Dp> = labels.mapIndexed { index, label ->
    naturalLabelWidth(label, textStyle, density, wrap = wrap) +
      horizontalPadding * BOTH_SIDES +
      (if (checked[index]) check else 0.dp)
  }
  val singleLine = widths(wrap = false, check = checkWidth)
  return if (singleLine.fold(0.dp) { sum, width -> sum + width } <= available) singleLine
  else widths(wrap = true, check = wrappedCheckWidth)
}

private fun Modifier.choiceGroup(filled: Boolean, allowOverflow: Boolean): Modifier =
  this.then(if (filled) Modifier.fillMaxWidth() else Modifier)
    .then(if (allowOverflow) Modifier else Modifier.height(IntrinsicSize.Min))
    .selectableGroup()

/**
 * Width weights for the options, or null when they keep their natural width (overflow allowed and
 * equal shares do not fit). Equal shares come first; an inline-only row whose labels fit side by
 * side splits the width by natural label width so a short word keeps one line.
 */
private fun choiceWeights(
  naturalWidths: List<Dp>,
  gaps: Dp,
  maxWidth: Dp,
  allowOverflow: Boolean,
): List<Float>? {
  val widest = naturalWidths.maxOrNull() ?: 0.dp
  return when {
    widest * naturalWidths.size + gaps <= maxWidth -> naturalWidths.map { 1f }
    allowOverflow -> null
    else -> naturalWidths.map { it.value }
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

private const val BOTH_SIDES = 2
private val WHITESPACE = Regex("\\s+")

/**
 * Label of one option. Overflow groups keep a single clipped line. Inline-only labels are centred
 * and wrap; a checked one that wraps starts right after the checkmark and keeps
 * [AppTheme.spacing.s] free at its end, a single line stays where it was.
 */
@Composable
private fun ChoiceLabel(
  label: String,
  style: TextStyle,
  measurer: TextMeasurer,
  allowOverflow: Boolean,
  isSelected: Boolean,
) {
  var overflowing by remember { mutableStateOf(false) }
  var wrapped by remember { mutableStateOf(false) }
  val endGap =
    if (isSelected && !allowOverflow) {
      Modifier.wrappedEndGap(AppTheme.spacing.s, label, style, measurer)
    } else {
      Modifier
    }
  Text(
    text = label,
    style = style,
    maxLines = if (allowOverflow) 1 else Int.MAX_VALUE,
    softWrap = !allowOverflow,
    overflow = TextOverflow.Clip,
    textAlign = if (allowOverflow || (isSelected && wrapped)) TextAlign.Start else TextAlign.Center,
    onTextLayout = {
      overflowing = it.hasVisualOverflow
      wrapped = it.lineCount > 1
    },
    modifier = endGap.fadeOverflow(overflowing, FadeOverflowOrientation.End),
  )
}

/** A last line meets a rounded cap, which cuts into the pill's rectangular padding. */
@Composable
private fun CheckedEndGap(visible: Boolean) {
  if (visible) Spacer(Modifier.width(AppTheme.spacing.xs))
}

/** Test tags of [ChoiceButtonGroup]. */
internal object ChoiceButtonGroupTags {
  /** The checkmark of the checked option. */
  const val CHECK = "choice_check"
}

/**
 * Leaves [gap] free after a label that does not fit on one line, so its wrapped lines are laid out
 * in the narrower width. A label that fits on one line is measured unchanged.
 */
private fun Modifier.wrappedEndGap(
  gap: Dp,
  label: String,
  style: TextStyle,
  measurer: TextMeasurer,
): Modifier = layout { measurable, constraints ->
  val singleLine = measurer.measure(label, style).size.width
  if (!constraints.hasBoundedWidth || singleLine <= constraints.maxWidth) {
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
  } else {
    val gapPx = gap.roundToPx()
    val inner =
      constraints.copy(minWidth = 0, maxWidth = (constraints.maxWidth - gapPx).coerceAtLeast(0))
    val placeable = measurable.measure(inner)
    // Take the whole width: the button centres its content, and a narrower label would be centred
    // back towards the rounded end, eating up the gap.
    layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
  }
}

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
