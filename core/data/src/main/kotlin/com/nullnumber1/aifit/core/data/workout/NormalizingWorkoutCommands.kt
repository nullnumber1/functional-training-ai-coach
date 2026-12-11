package com.nullnumber1.aifit.core.data.workout

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.time.Instant

/**
 * Truncates every [Instant] entering [WorkoutCommands] to the millisecond precision of Room's time
 * columns (D17) before delegating to storage. Room's converters truncate on write too, but keeping
 * the boundary here makes the value handed to storage observable and testable: a caller's record
 * and the same record read back or exported carry the same time.
 */
internal class NormalizingWorkoutCommands(private val delegate: WorkoutCommands) : WorkoutCommands {

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String =
    delegate.createGenerated(plan, checkin, promptVersion, at.toStoredPrecision(), placeId)

  override suspend fun applyEdit(id: String, edit: Edit) =
    delegate.applyEdit(id, edit.toStoredPrecision())

  override suspend fun start(id: String) = delegate.start(id)

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) =
    delegate.markBlockCompleted(id, blockIndex)

  override suspend fun logSet(id: String, log: SetLog) = delegate.logSet(id, log)

  override suspend fun saveMetconResult(id: String, result: MetconResult) =
    delegate.saveMetconResult(id, result)

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) =
    delegate.complete(id, feedback, at.toStoredPrecision())

  override suspend fun cancel(id: String) = delegate.cancel(id)

  override suspend fun restart(id: String) = delegate.restart(id)

  override suspend fun delete(id: String) = delegate.delete(id)

  override suspend fun replaceAll(records: List<WorkoutRecord>) =
    delegate.replaceAll(records.map { it.toStoredPrecision() })
}
