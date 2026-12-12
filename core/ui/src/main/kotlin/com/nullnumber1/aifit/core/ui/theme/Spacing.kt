package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale. Features never use raw dp (enforced by `designTokenCheck`). */
@Immutable
data class Spacing(
  val xxs: Dp = 2.dp,
  val xs: Dp = 4.dp,
  val s: Dp = 8.dp,
  val m: Dp = 12.dp,
  val l: Dp = 16.dp,
  val xl: Dp = 24.dp,
  val xxl: Dp = 32.dp,
  val section: Dp = 48.dp,
)

/** Component sizes that are design decisions, not layout accidents. */
@Immutable
data class Sizes(
  /** Minimum touch target; gym use with sweaty hands, so primary actions go larger. */
  val touchTarget: Dp = 48.dp,
  val primaryAction: Dp = 64.dp,
  val timerRing: Dp = 280.dp,
  val timerRingStroke: Dp = 12.dp,
  val emptyStateIcon: Dp = 96.dp,
  /** Anchor of a list row, block header or status (`ShapedIcon`). */
  val shapedIcon: Dp = 40.dp,
  /** Anchor of a section that matters more than its neighbours (accent island, block header). */
  val shapedIconLarge: Dp = 52.dp,
  /** Narrowest clock tile in a wrapping row; longer units simply make the tile wider. */
  val statTileMin: Dp = 96.dp,
  /** Checkmark inside the selected option of a choice group. */
  val choiceCheck: Dp = 16.dp,
  /** One dot of `LoadingDots`; about 0.3 em of body text. */
  val loadingDot: Dp = 5.dp,
  /** Swatch next to a legend label. */
  val legendSwatch: Dp = 8.dp,
  /** Smallest drawn bar, so a week with a short run still has a visible bar. */
  val chartBarMin: Dp = 8.dp,
)
