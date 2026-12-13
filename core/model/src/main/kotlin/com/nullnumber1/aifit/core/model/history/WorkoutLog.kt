package com.nullnumber1.aifit.core.model.history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Fact of one logged set or run round (F8, F18). Indices are zero-based. */
@Serializable
data class SetLog(
  @SerialName("block_index") val blockIndex: Int,
  @SerialName("item_index") val itemIndex: Int,
  @SerialName("set_index") val setIndex: Int,
  val kg: Double?,
  val reps: Int?,
  @SerialName("time_sec") val timeSec: Int?,
  val done: Boolean,
  /** Actual distance in meters, entered for a run item (F18); null for strength sets. */
  @SerialName("distance_m") val distanceM: Double? = null,
  /** Origin of the fact: a run is a set log with a distance or a time (F7, F19). */
  val source: FactSource = FactSource.Manual,
) {
  init {
    require(blockIndex >= 0 && itemIndex >= 0 && setIndex >= 0) {
      "SetLog indices must be non-negative, got block=$blockIndex item=$itemIndex set=$setIndex"
    }
  }
}

/** Result entered after a metcon timer ends: rounds, extra reps, time or a time cap (F8). */
@Serializable
data class MetconResult(
  @SerialName("block_index") val blockIndex: Int,
  val rounds: Int?,
  @SerialName("extra_reps") val extraReps: Int?,
  @SerialName("time_sec") val timeSec: Int?,
  @SerialName("capped_out") val cappedOut: Boolean,
  /** Origin of the fact: a timer draft or an extracted debrief result (F7, F19). */
  val source: FactSource = FactSource.Manual,
) {
  init {
    require(blockIndex >= 0) { "MetconResult.blockIndex must be non-negative, got $blockIndex" }
  }
}
