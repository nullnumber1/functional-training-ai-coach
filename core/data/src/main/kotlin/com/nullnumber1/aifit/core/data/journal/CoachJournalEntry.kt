package com.nullnumber1.aifit.core.data.journal

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One rewrite of the coach journal (layer 3, §5.3): a short summary and the number of completed
 * workouts it covers.
 */
@Serializable
data class CoachJournalEntry(
  val text: String,
  @SerialName("created_at") val createdAt: Instant,
  @SerialName("covered_completed_count") val coveredCompletedCount: Int,
)
