package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import java.time.DayOfWeek
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/**
 * Place pre-selected in a check-in (F3): the most recent completed workout on the same weekday,
 * otherwise the most recent workout's place, otherwise the first configured place. History ids of
 * deleted places are ignored. Null only when there is no history and no place at all.
 */
fun defaultPlaceId(options: CheckinOptions, now: Instant, zone: ZoneId): String? {
  val weekday = now.toJavaInstant().atZone(zone).toLocalDate().dayOfWeek
  val configured = options.places.map(Place::id).toSet()
  val sameWeekday =
    options.workouts
      .asSequence()
      .mapNotNull { completedOnWeekday(it, weekday, zone, configured) }
      .maxByOrNull { it.first }
      ?.second
  if (sameWeekday != null) return sameWeekday
  return options.workouts
    .asSequence()
    .mapNotNull { record ->
      val id = record.effectivePlaceId()
      if (id != null && id in configured) record.createdAt to id else null
    }
    .maxByOrNull { it.first }
    ?.second ?: options.places.firstOrNull()?.id
}

private fun completedOnWeekday(
  record: WorkoutRecord,
  weekday: DayOfWeek,
  zone: ZoneId,
  configured: Set<String>,
): Pair<Instant, String>? =
  record.completedAt
    ?.takeIf { record.status == WorkoutStatus.Completed }
    ?.takeIf { it.toJavaInstant().atZone(zone).toLocalDate().dayOfWeek == weekday }
    ?.let { at -> record.effectivePlaceId()?.takeIf { it in configured }?.let { at to it } }

/** The place column is authoritative; older records only carry it inside the check-in. */
private fun WorkoutRecord.effectivePlaceId(): String? = placeId ?: checkin?.placeId

/**
 * Portable items carried to [placeId] the last time the owner trained there (F3). Only check-ins
 * count: a workout generated without a check-in or a cancelled one says nothing about what was
 * carried.
 */
fun lastCarriedAt(workouts: List<WorkoutRecord>, placeId: String?): Set<EquipmentRef> {
  if (placeId == null) return emptySet()
  return workouts
    .asSequence()
    .filter { it.checkin != null && it.status != WorkoutStatus.Cancelled }
    .filter { it.effectivePlaceId() == placeId }
    .maxByOrNull { it.createdAt }
    ?.checkin
    ?.carried ?: emptySet()
}
