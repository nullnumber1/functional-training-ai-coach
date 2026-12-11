package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Test tag of the status badge row, used by layout checks on the title gap. */
internal const val BLOCK_HEADER_BADGES = "block_header_badges"

/**
 * Card above a block: kind anchor, title, a tertiary format badge, its state and the clock tiles.
 * Numbers are tiles rather than a sentence, and the state is stated once on the card instead of on
 * every exercise row. The label always follows [state], so visuals and TalkBack cannot drift apart.
 */
@Composable
fun BlockHeader(
  kind: BlockKind,
  format: BlockFormat,
  timerParts: List<DosePart>,
  modifier: Modifier = Modifier,
  state: BlockHeaderState = BlockHeaderState.Upcoming,
) {
  val palette = blockHeaderColors(state)
  val stateLabel = blockHeaderLabel(state)
  val title = stringResource(kind.labelRes())
  val formatLabel = stringResource(format.labelRes())
  // One spoken phrase on the heading, so TalkBack never prefers the state over kind and format.
  // Timer parts keep their own chip/tile phrases in the unmerged tree.
  val spoken =
    blockHeaderSpoken(
      title,
      formatLabel,
      stateLabel,
      timerParts,
      stringResource(R.string.value_with_unit),
    )
  Surface(
    color = palette.container,
    contentColor = palette.content,
    shape = MaterialTheme.shapes.extraLarge,
    modifier =
      modifier.semantics(mergeDescendants = true) {
        heading()
        contentDescription = spoken
      },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        BlockHeaderAnchor(kind, state)
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
        ) {
          Text(text = title, style = MaterialTheme.typography.titleLarge)
          FlowRow(
            modifier = Modifier.testTag(BLOCK_HEADER_BADGES),
            horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
          ) {
            StatusBadge(formatLabel, BadgeTone.Tertiary)
            if (stateLabel != null) {
              StatusBadge(
                label = stateLabel,
                tone = blockHeaderTone(state),
                icon = blockHeaderIcon(state),
              )
            }
          }
        }
      }
      if (timerParts.isNotEmpty()) {
        StatTileFlowRow(timerParts, containerColor = palette.tileContainer)
      }
    }
  }
}

/** A current block inverts its kind anchor so the glyph stays visible on the primary fill. */
@Composable
private fun BlockHeaderAnchor(kind: BlockKind, state: BlockHeaderState) {
  if (state == BlockHeaderState.Current) {
    val style = kind.style()
    ShapedIcon(
      icon = style.icon,
      shape = style.shape,
      containerColor = MaterialTheme.colorScheme.onPrimary,
      contentColor = MaterialTheme.colorScheme.primary,
      size = AppTheme.sizes.shapedIconLarge,
    )
  } else {
    BlockKindIcon(kind, size = AppTheme.sizes.shapedIconLarge)
  }
}

@Preview(name = "Block header states")
@Composable
private fun BlockHeaderPreview() {
  AppTheme {
    Surface {
      Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
        BlockHeader(
          kind = BlockKind.Metcon,
          format = BlockFormat.Intervals,
          timerParts =
            listOf(
              DosePart("4", "rounds"),
              DosePart("1", "min", followers = listOf(DoseSegment("30", "s work"))),
              DosePart("1", "min", followers = listOf(DoseSegment("15", "s rest"))),
            ),
          state = BlockHeaderState.Current,
        )
        BlockHeader(
          kind = BlockKind.Strength,
          format = BlockFormat.ForTime,
          timerParts = listOf(DosePart("10", "min cap")),
          state = BlockHeaderState.Locked,
        )
        BlockHeader(
          kind = BlockKind.Warmup,
          format = BlockFormat.Emom,
          timerParts = listOf(DosePart("10", "rounds"), DosePart("1", "min each")),
          state = BlockHeaderState.Completed,
        )
      }
    }
  }
}
