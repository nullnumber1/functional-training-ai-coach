package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.toJavaInstant

/** Completion date of a completed workout in [zone]. */
internal fun completedDate(record: WorkoutRecord, zone: ZoneId): LocalDate {
  val completedAt =
    checkNotNull(record.completedAt) { "Completed WorkoutRecord requires completedAt" }
  return completedAt.toJavaInstant().atZone(zone).toLocalDate()
}
