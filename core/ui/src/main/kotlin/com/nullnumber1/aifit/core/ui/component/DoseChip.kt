package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** One dose measure on a tonal pill: every number bold, its unit regular, all in one phrase. */
@Composable
fun DoseChip(
  part: DosePart,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
  /** Logged facts roll their numbers; prescribed doses stay a plain text chip. */
  rollNumbers: Boolean = false,
) {
  val numberStyle = AppTheme.numerals.chip.toSpanStyle()
  val rollingNumberStyle = AppTheme.numerals.chip.copy(color = contentColor)
  val text = buildAnnotatedString {
    part.segments.forEachIndexed { index, segment ->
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
    append(part.qualifierText)
  }
  val spoken = part.spoken(stringResource(R.string.value_with_unit))
  Surface(
    color = containerColor,
    contentColor = contentColor,
    shape = MaterialTheme.shapes.small,
    modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
  ) {
    if (rollNumbers) {
      Row(
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
      ) {
        part.segments.forEachIndexed { index, segment ->
          val gap = index != part.segments.lastIndex
          if (segment.unitFirst) {
            Text(
              buildAnnotatedString {
                append(segment.unit)
                append(' ')
                if (gap) append(' ')
              },
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              modifier = Modifier.alignByBaseline(),
            )
            RollingText(
              segment.value,
              style = rollingNumberStyle,
              modifier = Modifier.alignByBaseline(),
            )
          } else {
            RollingText(
              segment.value,
              style = rollingNumberStyle,
              modifier = Modifier.alignByBaseline(),
            )
            Text(
              buildAnnotatedString {
                append(' ')
                append(segment.unit)
                if (gap) append(' ')
              },
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              modifier = Modifier.alignByBaseline(),
            )
          }
        }
        if (part.qualifier.isNotEmpty()) {
          Text(
            part.qualifierText,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            modifier = Modifier.alignByBaseline(),
          )
        }
      }
    } else {
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        modifier =
          Modifier.padding(horizontal = AppTheme.spacing.s, vertical = AppTheme.spacing.xs),
      )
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
