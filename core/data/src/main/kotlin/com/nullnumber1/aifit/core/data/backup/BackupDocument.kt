package com.nullnumber1.aifit.core.data.backup

import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One availability override of the gym inventory in an F15 backup file. */
@Serializable data class EquipmentEntry(val equipment: Equipment, val status: EquipmentStatus)

/**
 * The whole exportable state in one JSON document (F15, §9): history, custom exercises, inventory,
 * seed and the coach journal. Settings and the AI key are deliberately not part of this contract.
 */
@Serializable
data class BackupDocument(
  @SerialName("schema_version") val schemaVersion: Int,
  @SerialName("exported_at") val exportedAt: Instant,
  val profile: Profile?,
  val equipment: List<EquipmentEntry>,
  @SerialName("custom_exercises") val customExercises: List<Exercise>,
  val workouts: List<WorkoutRecord>,
  val journal: List<CoachJournalEntry>,
) {
  companion object {
    /** Files with any other version are neither decoded nor imported. */
    const val CURRENT_VERSION = 1
  }
}
