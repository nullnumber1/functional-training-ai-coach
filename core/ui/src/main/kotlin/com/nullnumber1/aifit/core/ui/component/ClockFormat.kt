package com.nullnumber1.aifit.core.ui.component

import com.nullnumber1.aifit.core.ui.label.clockParts
import kotlin.time.Duration

/**
 * Formats a countdown as mm:ss, rounding fractional seconds up so the phase is still visible at its
 * end. Workouts never last an hour: anything longer is shown as 59:59, a negative duration as
 * 00:00.
 */
fun formatClock(remaining: Duration): String {
  val (minutes, seconds) = clockParts(remaining)
  return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}
