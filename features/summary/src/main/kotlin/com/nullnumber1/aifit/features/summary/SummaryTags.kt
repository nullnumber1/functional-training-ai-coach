package com.nullnumber1.aifit.features.summary

/** Test seams for the scroll edge, the pinned action and the block-kind anchors. */
internal object SummaryTags {
  const val SCROLL = "summary-scroll-content"
  const val PINNED = "summary-pinned-actions"

  fun blockIcon(index: Int): String = "summary-block-icon-$index"
}
