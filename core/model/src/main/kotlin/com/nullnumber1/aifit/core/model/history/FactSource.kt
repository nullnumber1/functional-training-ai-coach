package com.nullnumber1.aifit.core.model.history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Where a saved fact came from (D17, F7, F19). [Manual] marks facts written before the debrief flow
 * existed; [Timer] marks a draft saved automatically when a timed block's timer ended; [Debrief]
 * marks a result extracted from the voice debrief. History and stats read all three alike.
 */
@Serializable
enum class FactSource {
  @SerialName("manual") Manual,
  @SerialName("timer") Timer,
  @SerialName("debrief") Debrief,
}
