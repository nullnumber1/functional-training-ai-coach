package com.nullnumber1.aifit.core.ai.context

import kotlin.math.ceil

private const val CHARS_PER_TOKEN = 3.0

/** Cheap offline estimate: three characters per token, rounded up (§5.3). */
object TokenEstimator {
  fun estimate(text: String): Int = estimateLength(text.length)

  /** Same estimate for a known character count, so callers can budget without building strings. */
  fun estimateLength(chars: Int): Int = ceil(chars / CHARS_PER_TOKEN).toInt()
}
