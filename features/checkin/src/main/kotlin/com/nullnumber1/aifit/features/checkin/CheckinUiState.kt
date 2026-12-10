package com.nullnumber1.aifit.features.checkin

import com.nullnumber1.aifit.core.model.history.BodyArea

/** Immutable state of the check-in screen (F3). Only the duration is required. */
data class CheckinUiState(
  val minutes: Int? = null,
  val energy: Int? = null,
  val soreAreas: Set<BodyArea> = emptySet(),
  val note: String = "",
) {
  /** A workout can be generated as soon as a duration is selected. */
  val canGenerate: Boolean
    get() = minutes != null

  companion object {
    const val SHORT_MINUTES = 40
    const val LONG_MINUTES = 60
    const val MIN_ENERGY = 1
    const val MAX_ENERGY = 5
  }
}
