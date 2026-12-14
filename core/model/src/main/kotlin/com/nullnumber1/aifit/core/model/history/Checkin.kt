package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.EquipmentRef
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Part of the body the owner marks as sore before a session (F3). */
@Serializable
enum class BodyArea {
  @SerialName("shoulders") Shoulders,
  @SerialName("elbows") Elbows,
  @SerialName("wrists") Wrists,
  @SerialName("upper_back") UpperBack,
  @SerialName("lower_back") LowerBack,
  @SerialName("hips") Hips,
  @SerialName("knees") Knees,
  @SerialName("ankles") Ankles,
  @SerialName("neck") Neck,
}

/** Input collected before a workout is generated (F3). */
@Serializable
data class Checkin(
  val minutes: Int,
  val energy: Int?,
  @SerialName("sore_areas") val soreAreas: List<BodyArea>,
  val note: String?,
  @SerialName("place_id") val placeId: String? = null,
  val carried: Set<EquipmentRef> = emptySet(),
  /** Set only by a check-in the athlete filled in for a session with a partner. */
  @SerialName("with_partner") val withPartner: Boolean = false,
) {
  init {
    require(minutes == SHORT_MINUTES || minutes == LONG_MINUTES) {
      "Checkin.minutes must be $SHORT_MINUTES or $LONG_MINUTES, got $minutes"
    }
    if (energy != null) {
      require(energy in MIN_ENERGY..MAX_ENERGY) {
        "Checkin.energy must be in $MIN_ENERGY..$MAX_ENERGY, got $energy"
      }
    }
  }
}

private const val SHORT_MINUTES = 40
private const val LONG_MINUTES = 60
private const val MIN_ENERGY = 1
private const val MAX_ENERGY = 5
