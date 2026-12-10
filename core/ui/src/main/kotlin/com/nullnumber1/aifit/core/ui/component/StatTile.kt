package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.max

/**
 * Key number of a screen: the value large in `numerals.stat`, its unit in `labelMedium`. Reads as
 * one phrase ("45 min", "1 min 30 s rest") for accessibility. The unit never wraps or shrinks: a
 * word split across lines ("exerci/ses") is worse than a wider tile.
 */
@Composable
fun StatTile(
  part: DosePart,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  /** Stacked tiles put the unit beside the value so a whole word fits at a large font scale. */
  inlineUnit: Boolean = false,
) {
  val spoken = part.spoken(stringResource(R.string.value_with_unit))
  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.large,
    modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
  ) {
    val padding = Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
    if (inlineUnit) {
      Row(
        modifier = padding,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      ) {
        StatValue(part, Modifier.alignByBaseline())
        StatUnit(part, Modifier.alignByBaseline())
      }
    } else {
      Column(
        modifier = padding,
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        StatValue(part)
        StatUnit(part)
      }
    }
  }
}

@Composable
private fun StatValue(part: DosePart, modifier: Modifier = Modifier) {
  Text(text = statValue(part), style = AppTheme.numerals.stat, maxLines = 1, modifier = modifier)
}

@Composable
private fun StatUnit(part: DosePart, modifier: Modifier = Modifier) {
  val text = part.segments.last().unit
  val style = MaterialTheme.typography.labelMedium
  val measurer = rememberTextMeasurer()
  // Give the text exactly its own width: with softWrap=false Compose otherwise reports visual
  // overflow for the unused space of a wider box, even though the word is whole.
  val density = LocalDensity.current
  val pixels = measurer.measure(text, style = style, softWrap = false).size.width
  val width = (pixels / density.density).dp
  Text(text = text, style = style, softWrap = false, modifier = modifier.width(width))
}

/**
 * Numbers of all segments in `numerals.stat` with the units between them small ("1 min 30"), so a
 * duration keeps its seconds; the last unit goes on the line below.
 */
@Composable
private fun statValue(part: DosePart): AnnotatedString =
  statValueText(part, MaterialTheme.typography.labelMedium.toSpanStyle())

private fun statValueText(part: DosePart, unitStyle: SpanStyle): AnnotatedString =
  buildAnnotatedString {
    part.segments.forEachIndexed { index, segment ->
      if (index > 0) {
        append(' ')
        withStyle(unitStyle) { append(part.segments[index - 1].unit) }
        append(' ')
      }
      append(segment.value)
    }
  }

/**
 * Tiles of equal width in one row, as on the hero card and the plan header. A tile whose content is
 * wider than its share of the row makes the whole row stack: the decision is measured, not derived
 * from the font scale.
 */
@Composable
fun StatTileRow(
  parts: List<DosePart>,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  val textMeasurer = rememberTextMeasurer()
  val valueStyle = AppTheme.numerals.stat
  val unitStyle = MaterialTheme.typography.labelMedium
  val unitSpanStyle = unitStyle.toSpanStyle()
  val horizontalPadding = AppTheme.spacing.l
  SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
    val gap = AppTheme.spacing.s.roundToPx()
    val gaps = max(parts.size - 1, 0) * gap
    if (parts.isEmpty()) {
      layout(constraints.maxWidth, 0) {}
    } else {
      val slotWidth =
        if (constraints.hasBoundedWidth) (constraints.maxWidth - gaps) / parts.size else 0
      // Width of an unwrapped value and unit plus the tile padding: the row stacks if either
      // word is wider than its share. Measured with the same styles the tile renders with.
      val widths = parts.map { part ->
        val valueWidth =
          textMeasurer
            .measure(statValueText(part, unitSpanStyle), style = valueStyle, maxLines = 1)
            .size
            .width
        val unitWidth =
          textMeasurer
            .measure(part.segments.last().unit, style = unitStyle, maxLines = 1, softWrap = false)
            .size
            .width
        maxOf(valueWidth, unitWidth) + (horizontalPadding * 2).roundToPx()
      }
      val stack =
        !constraints.hasBoundedWidth ||
          widths.max() > slotWidth ||
          widths.sum() + gaps > constraints.maxWidth
      val tiles = parts.mapIndexed { index, part ->
        subcompose(index) {
          StatTile(
            part = part,
            modifier = if (stack) Modifier.fillMaxWidth() else Modifier,
            containerColor = containerColor,
            contentColor = contentColor,
            inlineUnit = stack,
          )
        }
      }
      if (stack) {
        val placed = tiles.map { slot ->
          slot.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        }
        val height = placed.sumOf { it.maxOf { tile -> tile.height } } + gaps
        layout(constraints.maxWidth, height) {
          var y = 0
          placed.forEach { row ->
            row.forEach { it.placeRelative(0, y) }
            y += row.maxOf { it.height } + gap
          }
        }
      } else {
        val height = tiles.maxOf { it.maxOf { tile -> tile.maxIntrinsicHeight(slotWidth) } }
        val placed = tiles.map { slot ->
          slot.map { it.measure(Constraints.fixed(slotWidth, height)) }
        }
        layout(constraints.maxWidth, height) {
          var x = 0
          placed.forEach { row ->
            row.forEach { it.placeRelative(x, 0) }
            x += slotWidth + gap
          }
        }
      }
    }
  }
}

/**
 * Tiles that keep their natural width and wrap at large font scales, for parameters inside a
 * `BlockHeader` where a fixed number of columns would clip a long unit.
 */
@Composable
fun StatTileFlowRow(
  parts: List<DosePart>,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    parts.forEach { part ->
      StatTile(
        part = part,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = Modifier.widthIn(min = AppTheme.sizes.statTileMin),
      )
    }
  }
}

@Preview
@Composable
private fun StatTileFlowRowPreview() {
  AppTheme {
    Surface {
      StatTileFlowRow(
        listOf(DosePart("4", "rounds"), DosePart("90", "s work"), DosePart("75", "s rest")),
      )
    }
  }
}

/** Duration, block count and exercise count of a workout, in the order screens show them. */
@Composable
fun workoutStatParts(minutes: Int, blocks: Int, exercises: Int): List<DosePart> =
  listOf(
    DosePart(minutes.toString(), stringResource(R.string.stat_unit_minutes)),
    DosePart(blocks.toString(), pluralStringResource(R.plurals.stat_unit_blocks, blocks)),
    DosePart(exercises.toString(), pluralStringResource(R.plurals.stat_unit_exercises, exercises)),
  )

@Preview
@Composable
private fun StatTileRowPreview() {
  AppTheme { Surface { StatTileRow(workoutStatParts(minutes = 45, blocks = 3, exercises = 9)) } }
}

@Preview
@Composable
private fun StatTilePreview() {
  AppTheme {
    Surface {
      StatTile(DosePart("1", "min", followers = listOf(DoseSegment("30", "s rest"))))
    }
  }
}
