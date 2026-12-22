package com.nullnumber1.aifit.core.data.workout

import androidx.room.withTransaction
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.WorkoutDao
import com.nullnumber1.aifit.core.data.db.WorkoutEntity
import com.nullnumber1.aifit.core.data.db.WorkoutWithDetails
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.requirePlanReplacement
import com.nullnumber1.aifit.core.model.history.withCanonicalExerciseIds
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * [WorkoutRepository] backed by Room. Reads live here; writes pass through
 * [NormalizingWorkoutCommands] to [RoomWorkoutCommands], so both storage classes stay within the
 * detekt function-count limit. Every multi-row write runs in one database transaction.
 */
class RoomWorkoutRepository(
  private val db: AifitDatabase,
  clock: Clock = Clock.System,
  private val places: PlaceRepository? = null,
  private val newId: () -> String = { UUID.randomUUID().toString() },
) :
  WorkoutRepository,
  WorkoutCommands by NormalizingWorkoutCommands(RoomWorkoutCommands(db, newId, clock)),
  DebriefCommands by RoomDebriefCommands(db),
  WorkoutInserter by RoomWorkoutImporter(db) {
  private val workouts = db.workoutDao()

  override fun observeAll(): Flow<List<WorkoutRecord>> =
    workouts.observeAll().map { rows -> rows.map { it.toCanonicalRecord() } }

  override fun observe(id: String): Flow<WorkoutRecord?> =
    workouts.observe(id).map { it?.toCanonicalRecord() }

  override suspend fun get(id: String): WorkoutRecord? = workouts.get(id)?.toCanonicalRecord()

  override fun observeNext(): Flow<WorkoutRecord?> =
    workouts.observeNext().map { it?.toCanonicalRecord() }

  override suspend fun recent(limit: Int): List<WorkoutRecord> =
    workouts.recent(limit).map { it.toCanonicalRecord() }

  override suspend fun completedCount(): Int = workouts.completedCount()

  override suspend fun pendingDebrief(): List<WorkoutRecord> =
    workouts.pendingDebrief().map { it.toCanonicalRecord() }

  override suspend fun all(): List<WorkoutRecord> = workouts.all().map { it.toCanonicalRecord() }

  override fun observePlaceNames(): Flow<Map<String, String>> =
    places?.observeAll()?.map { entries -> entries.associate { it.id to it.name } }
      ?: flowOf(emptyMap())

  override fun observePlaceTypes(): Flow<Map<String, PlaceType>> =
    places?.observeAll()?.map { entries -> entries.associate { it.id to it.type } }
      ?: flowOf(emptyMap())

  override suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String {
    val id = newId()
    db.withTransaction {
      workouts.requireNoOtherInProgress(id)
      // No cancelGeneratedExcept: the generated next workout stays untouched (F18).
      workouts.insert(
        WorkoutEntity(
          id = id,
          createdAt = at,
          status = WorkoutStatus.InProgress,
          checkin = null,
          plan = plan,
          promptVersion = 0,
          completedAt = null,
          completedBlocks = emptySet(),
          startedAt = at,
          placeId = placeId,
        ),
      )
    }
    return id
  }
}

/** All multi-row writes of [WorkoutRepository], in one transaction each. */
internal class RoomWorkoutCommands(
  private val db: AifitDatabase,
  private val newId: () -> String,
  private val clock: Clock,
) : WorkoutCommands {
  private val workouts = db.workoutDao()
  private val logs = db.workoutLogDao()
  private val edits = db.workoutEditDao()
  private val journal = db.coachJournalDao()

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String {
    val id = newId()
    db.withTransaction {
      workouts.cancelGeneratedExcept(id)
      workouts.insert(
        WorkoutEntity(
          id = id,
          createdAt = at,
          status = WorkoutStatus.Generated,
          checkin = checkin,
          plan = plan,
          promptVersion = promptVersion,
          completedAt = null,
          completedBlocks = emptySet(),
          placeId = checkin?.placeId ?: placeId,
        ),
      )
    }
    return id
  }

  override suspend fun applyEdit(id: String, edit: Edit) = db.withTransaction {
    val current = requireWorkout(id)
    check(
      current.workout.status == WorkoutStatus.Generated ||
        current.workout.status == WorkoutStatus.InProgress,
    ) {
      "Cannot edit a ${current.workout.status} workout: $id"
    }
    val record = current.toCanonicalRecord()
    check(record.plan == edit.before) { "Edit of $id is based on a stale plan" }
    record.requirePlanReplacement(edit.after)
    workouts.update(current.workout.copy(plan = edit.after))
    edits.insert(edit.toEntity(id))
  }

  override suspend fun start(id: String) = db.withTransaction {
    val current = requireWorkout(id).workout
    when (current.status) {
      WorkoutStatus.Generated -> {
        workouts.requireNoOtherInProgress(id)
        workouts.update(
          current.copy(
            status = WorkoutStatus.InProgress,
            startedAt = clock.now().toStoredPrecision(),
          ),
        )
      }
      WorkoutStatus.InProgress -> Unit
      else -> throw IllegalStateException("Cannot start a ${current.status} workout: $id")
    }
  }

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = db.withTransaction {
    val current = requireInProgress(id).workout
    require(blockIndex in current.plan.blocks.indices) {
      "Block $blockIndex is outside the plan of $id"
    }
    workouts.update(current.copy(completedBlocks = current.completedBlocks + blockIndex))
  }

  override suspend fun logSet(id: String, log: SetLog) = db.withTransaction {
    val current = requireInProgress(id).workout
    require(log.blockIndex in current.plan.blocks.indices) {
      "Block ${log.blockIndex} is outside the plan of $id"
    }
    require(log.itemIndex in current.plan.blocks[log.blockIndex].items.indices) {
      "Item ${log.itemIndex} is outside block ${log.blockIndex} of $id"
    }
    logs.upsertSetLog(log.toEntity(id))
  }

  override suspend fun saveMetconResult(id: String, result: MetconResult) = db.withTransaction {
    val current = requireInProgress(id).workout
    require(result.blockIndex in current.plan.blocks.indices) {
      "Block ${result.blockIndex} is outside the plan of $id"
    }
    logs.upsertMetconResult(result.toEntity(id))
  }

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = db.withTransaction {
    val current = requireWorkout(id).workout
    check(current.status == WorkoutStatus.Generated || current.status == WorkoutStatus.InProgress) {
      "Cannot complete a ${current.status} workout: $id"
    }
    workouts.update(current.copy(status = WorkoutStatus.Completed, completedAt = at))
    logs.upsertFeedback(feedback.toEntity(id))
    logs.deleteDebriefDraft(id)
  }

  override suspend fun cancel(id: String) = db.withTransaction {
    val current = requireWorkout(id).workout
    check(current.status == WorkoutStatus.Generated || current.status == WorkoutStatus.InProgress) {
      "Cannot cancel a ${current.status} workout: $id"
    }
    workouts.update(current.copy(status = WorkoutStatus.Cancelled))
    logs.deleteDebriefDraft(id)
  }

  override suspend fun restart(id: String) = db.withTransaction {
    val current = requireInProgress(id).workout
    // A store from before the rule may hold two workouts in progress. The start that follows a
    // restart would be refused, so refuse here, before any fact is dropped.
    workouts.requireNoOtherInProgress(id)
    logs.deleteSetLogs(id)
    logs.deleteMetconResults(id)
    logs.deleteDebriefDraft(id)
    workouts.update(
      current.copy(
        status = WorkoutStatus.Generated,
        completedBlocks = emptySet(),
        startedAt = null,
      ),
    )
  }

  override suspend fun delete(id: String) = db.withTransaction {
    uncoverInJournal(id)
    workouts.delete(id)
  }

  override suspend fun replaceAll(records: List<WorkoutRecord>) = db.withTransaction {
    workouts.deleteAll()
    records.forEach { record ->
      workouts.insert(record.toWorkoutEntity())
      record.edits.forEach { edits.insert(it.toEntity(record.id)) }
      record.setLogs.forEach { logs.upsertSetLog(it.toEntity(record.id)) }
      record.metconResults.forEach { logs.upsertMetconResult(it.toEntity(record.id)) }
      record.feedback?.let { logs.upsertFeedback(it.toEntity(record.id)) }
    }
  }

  /**
   * The coach journal covers the oldest `coveredCompletedCount` completed workouts. Without one of
   * them the count must drop too, or the next new workout would silently pass as covered.
   */
  private suspend fun uncoverInJournal(id: String) {
    val entry = journal.latest() ?: return
    val completed = workouts.completedIds()
    val covered = minOf(entry.coveredCompletedCount, completed.size)
    if (id in completed.takeLast(covered)) journal.setCoveredCount(entry.id, covered - 1)
  }

  private suspend fun requireWorkout(id: String): WorkoutWithDetails =
    workouts.get(id) ?: throw IllegalStateException("Workout not found: $id")

  private suspend fun requireInProgress(id: String): WorkoutWithDetails {
    val details = requireWorkout(id)
    check(details.workout.status == WorkoutStatus.InProgress) {
      "Workout $id is ${details.workout.status}, expected in progress"
    }
    return details
  }
}

/** One workout is in progress at a time (F7). Call it in the transaction that starts [id]. */
private suspend fun WorkoutDao.requireNoOtherInProgress(id: String) {
  val other = otherInProgressId(id)
  check(other == null) { "Cannot start $id: workout $other is in progress" }
}

/** One read path for every stored workout: merged ids never reach a consumer. */
private fun WorkoutWithDetails.toCanonicalRecord(): WorkoutRecord =
  toRecord().withCanonicalExerciseIds()
