package com.nullnumber1.aifit.core.data.profile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Seed and target weekly frequency entered on the first launch (F1, F14). */
@Serializable
data class Profile(
  val seed: String,
  @SerialName("frequency_per_week") val frequencyPerWeek: Int,
) {
  init {
    require(seed.isNotBlank()) { "Profile.seed must not be blank" }
    require(frequencyPerWeek in MIN_FREQUENCY..MAX_FREQUENCY) {
      "Profile.frequencyPerWeek must be in $MIN_FREQUENCY..$MAX_FREQUENCY, got $frequencyPerWeek"
    }
  }
}

/** The lowest target frequency, in workouts per week. */
const val MIN_FREQUENCY = 1

/** The highest target frequency, in workouts per week. */
const val MAX_FREQUENCY = 7
