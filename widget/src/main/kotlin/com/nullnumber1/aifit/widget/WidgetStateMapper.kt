package com.nullnumber1.aifit.widget

import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.time.toJavaInstant

/** Turns the two records the widget needs into its renderable state. */
object WidgetStateMapper {

  fun map(
    next: WorkoutRecord?,
    lastCompleted: WorkoutRecord?,
    today: LocalDate,
    zone: ZoneId,
  ): WidgetState {
    if (next != null) {
      return WidgetState.Next(
        workoutId = next.id,
        title = next.plan.title,
        blockKinds = next.plan.blocks.map { it.kind },
        inProgress = next.status == WorkoutStatus.InProgress,
        estimatedMinutes = next.plan.estimatedMinutes,
        exerciseCount = next.plan.blocks.sumOf { it.items.size },
        isRunSession = next.isRunSession(),
      )
    }

    val days =
      lastCompleted?.completedAt?.let { completedAt ->
        val completedDate = completedAt.toJavaInstant().atZone(zone).toLocalDate()
        ChronoUnit.DAYS.between(completedDate, today).toInt().coerceAtLeast(0)
      }
    return WidgetState.NoNext(days)
  }
}
