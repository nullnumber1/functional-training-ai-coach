package com.nullnumber1.aifit.core.data.backup

import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One availability override of the gym inventory in a version 1 backup file. */
@Serializable data class EquipmentEntry(val equipment: Equipment, val status: EquipmentStatus)

/**
 * The whole exportable state in one JSON document (F15, §9): history, catalog, places, the custom
 * equipment pool, carried equipment, seed and the coach journal. Settings and the AI key are
 * deliberately not part of this contract.
 */
@Serializable
data class BackupDocument(
  @SerialName("schema_version") val schemaVersion: Int,
  @SerialName("exported_at") val exportedAt: Instant,
  val profile: Profile?,
  val places: List<Place>,
  @SerialName("custom_equipment") val customEquipment: List<CustomEquipment>,
  @SerialName("carried_equipment") val carriedEquipment: Set<EquipmentRef>,
  @SerialName("custom_exercises") val customExercises: List<Exercise>,
  val workouts: List<WorkoutRecord>,
  val journal: List<CoachJournalEntry>,
) {
  companion object {
    /** Version 1 files are read and upgraded; versions up to [CURRENT_VERSION] are accepted. */
    const val LEGACY_VERSION = 1

    /** Version 3 adds the debrief follow-up turns to the feedback; version 2 files still import. */
    const val CURRENT_VERSION = 3
  }
}

/** Version 1 had one global gym inventory instead of places and the rest of the pool state. */
@Serializable
internal data class LegacyBackupDocument(
  @SerialName("schema_version") val schemaVersion: Int,
  @SerialName("exported_at") val exportedAt: Instant,
  val profile: Profile?,
  val equipment: List<EquipmentEntry>,
  @SerialName("custom_exercises") val customExercises: List<Exercise>,
  val workouts: List<WorkoutRecord>,
  val journal: List<CoachJournalEntry>,
)
