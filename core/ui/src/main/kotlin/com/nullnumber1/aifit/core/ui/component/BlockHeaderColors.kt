package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.DEFAULT_VALUE_PATTERN
import com.nullnumber1.aifit.core.ui.label.DosePart

/** Card and tile colours of one block state; a locked card needs inverted tile depth. */
internal data class BlockHeaderColors(
  val container: Color,
  val content: Color,
  val tileContainer: Color,
)

/** States painted with the highlighted primary fill and an inverted kind anchor. */
internal fun BlockHeaderState.isHighlighted(): Boolean =
  this == BlockHeaderState.Current || this == BlockHeaderState.UpNext

@Composable
internal fun blockHeaderColors(state: BlockHeaderState): BlockHeaderColors {
  val colors = MaterialTheme.colorScheme
  val (container, content) =
    when (state) {
      BlockHeaderState.Current,
      BlockHeaderState.UpNext -> colors.primary to colors.onPrimary
      BlockHeaderState.Locked -> colors.surfaceContainerHigh to colors.onSurface
      BlockHeaderState.Completed -> colors.secondaryContainer to colors.onSecondaryContainer
      BlockHeaderState.Upcoming -> colors.surfaceContainerLow to colors.onSurface
    }
  val tileContainer =
    if (state == BlockHeaderState.Locked) colors.surfaceContainerLowest
    else colors.surfaceContainerHigh
  return BlockHeaderColors(container, content, tileContainer)
}

/** The one label of a state; null for an upcoming block with no badge to announce. */
@Composable
internal fun blockHeaderLabel(state: BlockHeaderState): String? =
  when (state) {
    BlockHeaderState.Current -> stringResource(R.string.block_header_state_current)
    BlockHeaderState.UpNext -> stringResource(R.string.block_header_state_up_next)
    BlockHeaderState.Locked -> stringResource(R.string.block_header_state_locked)
    BlockHeaderState.Completed -> stringResource(R.string.block_header_state_completed)
    BlockHeaderState.Upcoming -> null
  }

/** One phrase for TalkBack: the state must never replace the kind and format of the block. */
internal fun blockHeaderSpoken(
  title: String,
  format: String,
  stateLabel: String?,
  timerParts: List<DosePart>,
  valuePattern: String = DEFAULT_VALUE_PATTERN,
): String = buildList {
  add(title)
  add(format)
  if (stateLabel != null) add(stateLabel)
  timerParts.forEach { add(it.spoken(valuePattern)) }
}
  .joinToString(", ")

internal fun blockHeaderTone(state: BlockHeaderState): BadgeTone =
  when (state) {
    BlockHeaderState.Current,
    BlockHeaderState.UpNext,
    BlockHeaderState.Completed -> BadgeTone.Primary
    BlockHeaderState.Locked,
    BlockHeaderState.Upcoming -> BadgeTone.Neutral
  }

internal fun blockHeaderIcon(state: BlockHeaderState): ImageVector? =
  when (state) {
    BlockHeaderState.Locked -> Icons.Default.Lock
    BlockHeaderState.Completed -> Icons.Default.Check
    BlockHeaderState.Current,
    BlockHeaderState.UpNext,
    BlockHeaderState.Upcoming -> null
  }
