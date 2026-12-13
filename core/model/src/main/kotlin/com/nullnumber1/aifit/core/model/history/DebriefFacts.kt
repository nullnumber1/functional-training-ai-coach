package com.nullnumber1.aifit.core.model.history

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Actual results extracted from a debrief, keyed by the indices of the plan they came from (D17,
 * D19). Runs are set logs carrying a distance or a time, so they share [setLogs] with strength
 * facts. A repository stamps [FactSource.Debrief] on every row; a caller's own source is ignored.
 */
@Serializable
@SerialName("debrief_facts")
data class DebriefFacts(
  @SerialName("set_logs") val setLogs: List<SetLog> = emptyList(),
  @SerialName("metcon_results") val metconResults: List<MetconResult> = emptyList(),
)
