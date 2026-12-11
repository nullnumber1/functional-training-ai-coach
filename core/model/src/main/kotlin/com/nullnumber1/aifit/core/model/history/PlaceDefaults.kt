package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.EquipmentRef
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/**
 * Place pre-selected in a check-in (F3): the most recent completed workout on the same weekday,
 * otherwise the most recent workout's place, otherwise the first configured place. Null only when
 * there is no history and no place at all.
 */
fun defaultPlaceId(options: CheckinOptions, now: Instant, zone: ZoneId): String? {
  val weekday = now.toJavaInstant().atZone(zone).toLocalDate().dayOfWeek
  val sameWeekday =
    options.workouts
      .asSequence()
      .filter { it.status == WorkoutStatus.Completed && it.completedAt != null }
      .filter { record ->
        checkNotNull(record.completedAt).toJavaInstant().atZone(zone).toLocalDate().dayOfWeek ==
          weekday
      }
      .mapNotNull { it.checkin?.placeId?.let { id -> it.completedAt!! to id } }
      .maxByOrNull { it.first }
      ?.second
  if (sameWeekday != null) return sameWeekday
  val lastUsed =
    options.workouts
      .asSequence()
      .mapNotNull { record -> record.checkin?.placeId?.let { record.createdAt to it } }
      .maxByOrNull { it.first }
      ?.second
  return lastUsed ?: options.places.firstOrNull()?.id
}

/** Portable items carried to [placeId] the last time the owner trained there (F3). */
fun lastCarriedAt(workouts: List<WorkoutRecord>, placeId: String?): Set<EquipmentRef> {
  if (placeId == null) return emptySet()
  return workouts
    .asSequence()
    .filter { it.checkin?.placeId == placeId }
    .maxByOrNull { it.createdAt }
    ?.checkin
    ?.carried ?: emptySet()
}
