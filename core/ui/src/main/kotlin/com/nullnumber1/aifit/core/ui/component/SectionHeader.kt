package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.roundToInt

/**
 * Section title in `titleLarge` with an optional count badge, as in "Blocks 3". The title starts at
 * the caller's content edge; place it in the same padded container as the cards below it. When the
 * title wraps, the badge follows the end of its last line instead of the row's far edge.
 */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null) {
  if (count == null) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      modifier = modifier.semantics { heading() },
    )
    return
  }
  var placement by remember { mutableStateOf<BadgePlacement?>(null) }
  SubcomposeLayout(modifier.semantics { heading() }) { constraints ->
    val gap = AppTheme.spacing.s.toPx().roundToInt()
    // The badge is measured first so the title never takes the space the badge needs: a long last
    // line wraps earlier instead of pushing the overlay past the header's right edge.
    val badge =
      subcompose(SectionHeaderSlot.Badge) { CountBadge(count) }.first().measure(Constraints())
    val title =
      subcompose(SectionHeaderSlot.Title) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            onTextLayout = { result ->
              val lastLine = result.lineCount - 1
              val next =
                BadgePlacement(
                  x = result.getLineRight(lastLine),
                  top = result.getLineTop(lastLine),
                  height = result.getLineBottom(lastLine) - result.getLineTop(lastLine),
                )
              // Writing an equal value keeps layout from re-triggering composition.
              if (placement != next) placement = next
            },
          )
        }
        .first()
        .measure(
          constraints.copy(
            minWidth = 0,
            maxWidth = (constraints.maxWidth - badge.width - gap).coerceAtLeast(0),
          ),
        )
    val width =
      if (constraints.hasFixedWidth) constraints.maxWidth else title.width + badge.width + gap
    layout(width, maxOf(title.height, badge.height)) {
      title.place(0, 0)
      // The layout callback has reported the last line by this point, so the placement is current.
      val line = placement
      if (line != null) {
        badge.place(
          x = (line.x + gap).roundToInt().coerceAtMost(width - badge.width),
          y = (line.top + (line.height - badge.height) / 2f).roundToInt(),
        )
      }
    }
  }
}

private enum class SectionHeaderSlot {
  Title,
  Badge,
}

/** Position of the count relative to the title's last line, in the title's local pixel space. */
private data class BadgePlacement(val x: Float, val top: Float, val height: Float)

@Preview
@Composable
private fun SectionHeaderPreview() {
  AppTheme { Surface { SectionHeader("Blocks", count = 3) } }
}
