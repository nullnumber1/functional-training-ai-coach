package com.nullnumber1.aifit.core.ui.component

/** A Material 3 list item top-aligns its leading icon once the content reaches three lines. */
private const val TOP_ALIGN_MIN_LINES = 3

/**
 * Material 3 aligns a leading icon with the top of the first content line when the content column
 * has three or more lines; one and two lines keep the icon centered. [extraLines] counts content
 * wrapped onto its own line below the labels, such as a dose chip or a rating badge.
 */
fun shouldTopAlignLeadingIcon(
  kindLines: Int,
  formatLines: Int,
  extraLines: Int = 0,
): Boolean = kindLines + formatLines + extraLines >= TOP_ALIGN_MIN_LINES
