package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * One dose measure on a tonal pill: every number bold, its unit regular, all in one phrase. When
 * the phrase is wider than the available width the pill grows taller and wraps the phrase inside
 * itself; nothing is clipped and a number never loses its unit (#440).
 */
@Composable
fun DoseChip(
  part: DosePart,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  /** Logged facts roll their numbers; prescribed doses stay a plain text chip. */
  rollNumbers: Boolean = false,
) = DoseChipWithLayout(part, {}, modifier, containerColor, contentColor, rollNumbers)

/** [DoseChip] that reports the layout of every text it draws, for layout tests. */
@Composable
internal fun DoseChipWithLayout(
  part: DosePart,
  onTextLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  rollNumbers: Boolean = false,
) {
  val spoken = part.spoken(stringResource(R.string.value_with_unit))
  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.small,
    modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
  ) {
    val padding = Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs)
    if (rollNumbers) {
      RollingDose(part, contentColor, onTextLayout, padding)
    } else {
      WrappingDoseText(part, contentColor, onTextLayout, padding)
    }
  }
}

/**
 * The plain chip text. It is measured and drawn here rather than by `Text`, because the drawn
 * string depends on the width: spaces that must not break become no-break spaces ([keptJoints]).
 * The text that fits one line is drawn unchanged, so a one-line chip looks exactly as before. The
 * semantics text keeps plain spaces; the chip itself speaks one content description.
 */
@Composable
private fun WrappingDoseText(
  part: DosePart,
  contentColor: Color,
  onTextLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  val numberStyle = AppTheme.numerals.chip.toSpanStyle()
  val style = MaterialTheme.typography.labelLarge.copy(color = contentColor)
  val measurer = rememberTextMeasurer()
  val oneLine = remember(part, numberStyle) { part.oneLineText(numberStyle) }
  val words = remember(part) { part.words() }
  val layout = remember { mutableStateOf<TextLayoutResult?>(null) }
  val reportLayout by rememberUpdatedState(onTextLayout)
  val measurePolicy =
    remember(oneLine, words, style, numberStyle, measurer) {
      DoseTextMeasurePolicy(oneLine, words, style, numberStyle, measurer) {
        layout.value = it
        reportLayout(it)
      }
    }
  Layout(
    modifier =
      modifier
        .semantics {
          text = AnnotatedString(oneLine.text)
          getTextLayoutResult { results -> layout.value?.let(results::add) != null }
        }
        .drawBehind { layout.value?.let { drawText(it) } },
    measurePolicy = measurePolicy,
  )
}

private class DoseTextMeasurePolicy(
  private val oneLine: AnnotatedString,
  private val words: DoseWords,
  private val style: TextStyle,
  private val numberStyle: SpanStyle,
  private val measurer: TextMeasurer,
  private val onLayout: (TextLayoutResult) -> Unit,
) : MeasurePolicy {

  override fun MeasureScope.measure(
    measurables: List<Measurable>,
    constraints: Constraints,
  ): MeasureResult {
    val text = drawnText(constraints)
    val result =
      measurer.measure(
        text,
        style,
        constraints = constraints,
        density = this,
        layoutDirection = layoutDirection,
      )
    onLayout(result)
    return layout(
      result.size.width,
      result.size.height,
      mapOf(
        FirstBaseline to result.firstBaseline.roundToInt(),
        LastBaseline to result.lastBaseline.roundToInt(),
      ),
    ) {}
  }

  /**
   * The one-line text when it fits, otherwise the words with no-break spaces where the order of
   * preference forbids a break. A single word wider than the whole line still breaks inside itself:
   * no line can hold it (#440).
   */
  private fun MeasureScope.drawnText(constraints: Constraints): AnnotatedString {
    val width = constraints.maxWidth
    fun fits(text: AnnotatedString): Boolean =
      !constraints.hasBoundedWidth ||
        measurer
          .measure(
            text,
            style,
            softWrap = false,
            density = this,
            layoutDirection = layoutDirection,
          )
          .size
          .width <= width
    return if (fits(oneLine)) {
      oneLine
    } else {
      words.drawn(
        keptJoints(words) { from, to -> fits(words.range(from, to, numberStyle)) },
        numberStyle,
      )
    }
  }

  override fun IntrinsicMeasureScope.minIntrinsicWidth(
    measurables: List<IntrinsicMeasurable>,
    height: Int,
  ): Int = intrinsics(this).minIntrinsicWidth.let(::ceil).toInt()

  override fun IntrinsicMeasureScope.maxIntrinsicWidth(
    measurables: List<IntrinsicMeasurable>,
    height: Int,
  ): Int = intrinsics(this).maxIntrinsicWidth.let(::ceil).toInt()

  override fun IntrinsicMeasureScope.minIntrinsicHeight(
    measurables: List<IntrinsicMeasurable>,
    width: Int,
  ): Int = heightAt(this, width)

  override fun IntrinsicMeasureScope.maxIntrinsicHeight(
    measurables: List<IntrinsicMeasurable>,
    width: Int,
  ): Int = heightAt(this, width)

  private fun intrinsics(scope: IntrinsicMeasureScope) =
    measurer
      .measure(
        oneLine,
        style,
        softWrap = false,
        density = scope,
        layoutDirection = scope.layoutDirection,
      )
      .multiParagraph
      .intrinsics

  private fun heightAt(scope: IntrinsicMeasureScope, width: Int): Int =
    measurer
      .measure(
        oneLine,
        style,
        constraints = Constraints(maxWidth = width),
        density = scope,
        layoutDirection = scope.layoutDirection,
      )
      .size
      .height
}

/** The phrase as one line, exactly as the chip has always drawn it. */
private fun DosePart.oneLineText(numberStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
  segments.forEachIndexed { index, segment ->
    if (index > 0) append(' ')
    val number = { withStyle(numberStyle) { append(segment.value) } }
    if (segment.unitFirst) {
      append(segment.unit)
      append(' ')
      number()
    } else {
      number()
      append(' ')
      append(segment.unit)
    }
  }
  append(qualifierText)
}

/**
 * Logged facts: each number-and-unit pair is one group that moves to the next line as a whole,
 * baselines aligned within a line; the qualifier travels with the last pair.
 */
@Composable
private fun RollingDose(
  part: DosePart,
  contentColor: Color,
  onTextLayout: (TextLayoutResult) -> Unit,
  modifier: Modifier = Modifier,
) {
  val numberStyle = AppTheme.numerals.chip.copy(color = contentColor)
  val unitStyle = MaterialTheme.typography.labelLarge
  Layout(
    modifier = modifier,
    content = {
      part.segments.forEachIndexed { index, segment ->
        val last = index == part.segments.lastIndex
        val gap = if (last) "" else " "
        val qualifier = if (last) part.qualifierText else ""
        RollingDoseGroup(
          value = segment.value,
          numberStyle = numberStyle,
          leading = if (segment.unitFirst) "${segment.unit} $gap" else null,
          trailing =
            if (segment.unitFirst) qualifier.takeIf { it.isNotEmpty() }
            else " ${segment.unit}$qualifier$gap",
          unitStyle = unitStyle,
          onTextLayout = onTextLayout,
        )
      }
    },
  ) { measurables, constraints ->
    val groupConstraints = constraints.copy(minWidth = 0, minHeight = 0)
    val groups = measurables.map { it.measure(groupConstraints) }
    flowLines(groups, constraints)
  }
}

/** Places [groups] left to right, starting a new line when the next group does not fit. */
private fun MeasureScope.flowLines(
  groups: List<Placeable>,
  constraints: Constraints,
): MeasureResult {
  val lines = mutableListOf(mutableListOf<Placeable>())
  var x = 0
  groups.forEach { group ->
    if (x > 0 && constraints.hasBoundedWidth && x + group.width > constraints.maxWidth) {
      lines.add(mutableListOf())
      x = 0
    }
    lines.last().add(group)
    x += group.width
  }
  val baselines = lines.map { line -> line.maxOf { it.baseline() } }
  val heights = lines.mapIndexed { index, line ->
    baselines[index] + line.maxOf { it.height - it.baseline() }
  }
  val width = constraints.constrainWidth(lines.maxOf { line -> line.sumOf { it.width } })
  val height = constraints.constrainHeight(heights.sum())
  return layout(width, height, mapOf(FirstBaseline to baselines.first())) {
    var y = 0
    lines.forEachIndexed { index, line ->
      var lineX = 0
      line.forEach {
        it.placeRelative(lineX, y + baselines[index] - it.baseline())
        lineX += it.width
      }
      y += heights[index]
    }
  }
}

private fun Placeable.baseline(): Int =
  this[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: height

/**
 * One number with its unit text. The unit text wraps beside the number at its own word spaces; it
 * moves under the number only when its first word does not fit beside it, so a number and the first
 * word of its unit part only when the two together are wider than the line. When a later unit word
 * is wider than the room beside the number, only the first word stays there and the rest starts a
 * full-width line, so no unit word is split (#440).
 */
@Composable
private fun RollingDoseGroup(
  value: String,
  numberStyle: TextStyle,
  leading: String?,
  trailing: String?,
  unitStyle: TextStyle,
  onTextLayout: (TextLayoutResult) -> Unit,
) {
  val measurer = rememberTextMeasurer()
  val words = trailing?.trim()?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
  val firstWord = words.firstOrNull().orEmpty()
  val headText = " $firstWord"
  Layout(
    content = {
      if (leading != null) Text(leading, style = unitStyle, onTextLayout = onTextLayout)
      RollingText(value, style = numberStyle)
      if (trailing != null) {
        // Only the texts the measure below picks are measured, so only those report a layout.
        // The whole unit text alone carries the semantics text; the split pair is a drawn copy.
        Text(trailing, style = unitStyle, onTextLayout = onTextLayout)
        if (words.size > 1) {
          Text(
            headText,
            style = unitStyle,
            onTextLayout = onTextLayout,
            modifier = Modifier.clearAndSetSemantics {},
          )
          Text(
            trailing.trimStart().removePrefix(firstWord).trimStart(),
            style = unitStyle,
            onTextLayout = onTextLayout,
            modifier = Modifier.clearAndSetSemantics {},
          )
        }
      }
    },
  ) { measurables, constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val maxWidth = loose.maxWidth
    var index = 0
    val leadingText = leading?.let { measurables[index++].measure(loose) }
    val number = measurables[index++].measure(loose)
    val unitTexts = trailing?.let {
      UnitTexts(
        measurables[index],
        measurables.getOrNull(index + 1),
        measurables.getOrNull(index + 2),
      )
    }
    // Rows of the group, each aligned by baseline; a row is a list of placeables side by side.
    val rows = mutableListOf<List<Placeable>>()
    if (leadingText != null) {
      if (leadingText.width + number.width <= maxWidth) rows.add(listOf(leadingText, number))
      else rows.addAll(listOf(listOf(leadingText), listOf(number)))
    } else {
      rows.add(listOf(number))
    }
    if (unitTexts != null) {
      placeTrailing(rows, unitTexts, words, loose) { text ->
        measurer
          .measure(text, unitStyle, density = this, layoutDirection = layoutDirection)
          .size
          .width
      }
    }
    layoutRows(rows)
  }
}

/**
 * The unit text after a number: [whole], or its first word [head] and the rest [tail]; the split
 * pair exists only for a unit of more than one word.
 */
private class UnitTexts(val whole: Measurable, val head: Measurable?, val tail: Measurable?)

/**
 * Adds the unit text after the number in the last of [rows]: beside the number when its first word
 * fits there, whole when every later word fits there too, otherwise only the first word beside and
 * the rest on a full-width row below.
 */
private fun placeTrailing(
  rows: MutableList<List<Placeable>>,
  texts: UnitTexts,
  words: List<String>,
  loose: Constraints,
  textWidth: (String) -> Int,
) {
  val besideWidth =
    if (loose.hasBoundedWidth) loose.maxWidth - rows.last().sumOf { it.width } else loose.maxWidth
  val beside = if (loose.hasBoundedWidth) loose.copy(maxWidth = besideWidth) else loose
  val head = texts.head
  val tail = texts.tail
  when {
    textWidth(" ${words.firstOrNull().orEmpty()}") > besideWidth ->
      rows.add(listOf(texts.whole.measure(loose)))
    head == null || tail == null || words.drop(1).all { textWidth(it) <= besideWidth } ->
      rows[rows.lastIndex] = rows.last() + texts.whole.measure(beside)
    else -> {
      rows[rows.lastIndex] = rows.last() + head.measure(beside)
      rows.add(listOf(tail.measure(loose)))
    }
  }
}

/** Stacks [rows], each aligned by baseline; the first baseline is the group's. */
private fun MeasureScope.layoutRows(rows: List<List<Placeable>>): MeasureResult {
  val baselines = rows.map { row -> row.maxOf { it.baseline() } }
  val heights = rows.mapIndexed { i, row -> baselines[i] + row.maxOf { it.height - it.baseline() } }
  val width = rows.maxOf { row -> row.sumOf { it.width } }
  return layout(width, heights.sum(), mapOf(FirstBaseline to baselines.first())) {
    var y = 0
    rows.forEachIndexed { i, row ->
      var x = 0
      row.forEach {
        it.placeRelative(x, y + baselines[i] - it.baseline())
        x += it.width
      }
      y += heights[i]
    }
  }
}

/** Chips of one dose, wrapping onto the next line when the row is narrow. */
@Composable
fun DoseChipRow(parts: List<DosePart>, modifier: Modifier = Modifier) {
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
  ) {
    parts.forEach { DoseChip(it) }
  }
}

/**
 * The narrowest width a [DoseChipRow] of [parts] can take without breaking a word inside itself:
 * the widest word of any chip plus the chip's side padding; zero for no parts (#440).
 */
@Composable
fun doseChipRowMinWidth(parts: List<DosePart>): Dp {
  val numberStyle = AppTheme.numerals.chip.toSpanStyle()
  val style = MaterialTheme.typography.labelLarge
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val widest =
    remember(parts, numberStyle, style, measurer, density) {
      parts
        .flatMap { part ->
          val words = part.words()
          words.words.indices.map { index -> words.range(index, index, numberStyle) }
        }
        .maxOfOrNull { word ->
          measurer.measure(word, style, softWrap = false, density = density).size.width
        } ?: 0
    }
  return if (widest == 0) 0.dp else with(density) { widest.toDp() } + AppTheme.spacing.s * 2
}

@Preview
@Composable
private fun DoseChipRowPreview() {
  AppTheme {
    Surface {
      DoseChipRow(
        listOf(
          DosePart("3", "sets"),
          DosePart("8", "reps"),
          DosePart("60", "kg"),
          DosePart("7", "RPE", true),
        ),
      )
    }
  }
}

@Preview
@Composable
private fun DoseChipPreview() {
  AppTheme { Surface { DoseChip(DosePart("60", "kg")) } }
}
