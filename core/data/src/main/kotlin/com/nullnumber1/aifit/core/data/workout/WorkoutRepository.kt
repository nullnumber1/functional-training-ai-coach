package com.nullnumber1.aifit.core.data.workout

import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Reading side of [WorkoutRepository]. */
interface WorkoutQueries {
  /** All workouts, newest first (`createdAt` descending). */
  fun observeAll(): Flow<List<WorkoutRecord>>

  /** One workout, or `null` when it is absent. */
  fun observe(id: String): Flow<WorkoutRecord?>

  suspend fun get(id: String): WorkoutRecord?

  /** The newest in-progress workout, otherwise the newest generated one (F9). */
  fun observeNext(): Flow<WorkoutRecord?>

  /** Completed workouts, latest completion first. */
  suspend fun recent(limit: Int): List<WorkoutRecord>

  suspend fun completedCount(): Int

  /** All workouts, oldest first (export, F15). */
  suspend fun all(): List<WorkoutRecord>

  /**
   * Display names of places by id (F17). Implementers that have no place store report no names;
   * callers fall back to the id.
   */
  fun observePlaceNames(): Flow<Map<String, String>> = flowOf(emptyMap())
}

/** Writing side of [WorkoutRepository]. */
interface WorkoutCommands {
  /** Creates a generated workout and cancels every other generated one (F9); returns its id. */
  suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    /** Place of an implicit generation that has no check-in (F9). */
    placeId: String? = null,
  ): String

  /** Atomically saves a "before -> after" edit and switches the current plan to `after` (F6). */
  suspend fun applyEdit(id: String, edit: Edit)

  suspend fun start(id: String)

  suspend fun markBlockCompleted(id: String, blockIndex: Int)

  /** Upserts a logged set by (block, item, set) (F8). */
  suspend fun logSet(id: String, log: SetLog)

  /** Upserts a metcon result by block (F8). */
  suspend fun saveMetconResult(id: String, result: MetconResult)

  suspend fun complete(id: String, feedback: Feedback, at: Instant)

  suspend fun cancel(id: String)

  /**
   * Reopens an in-progress workout at its first block: drops its logged sets and metcon results and
   * clears completed blocks (F7, #372). Plan and edits stay untouched.
   */
  suspend fun restart(id: String)

  /** Removes one workout; child rows go with it by ON DELETE CASCADE (#403). */
  suspend fun delete(id: String)

  /** Replaces the whole history with [records] in one transaction (import, F15). */
  suspend fun replaceAll(records: List<WorkoutRecord>)
}

/** Starting a run without generation uses its own insert path (F18). */
interface RunSessionCreator {
  /**
   * Stores a run session as in progress, without a prompt, and never cancels a generated workout
   * the owner may still want to do.
   */
  suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String =
    throw UnsupportedOperationException("Run sessions need an in-progress insert")
}

/** One-off insertion of legacy records without replacing the owner's existing history (#33). */
interface WorkoutInserter {
  /** Inserts [record] when its id is free; returns false and changes nothing when it is taken. */
  suspend fun insertIfAbsent(record: WorkoutRecord): Boolean
}

/**
 * Storage of whole [WorkoutRecord]s: plan, edits, facts and feedback (#57). Callers see one
 * interface; the halves keep each declaration within the detekt function-count limit.
 *
 * Time columns hold epoch milliseconds. Every [Instant] entering the repository is truncated to
 * that precision, so an object held by a caller and the same record read back or exported match.
 */
interface WorkoutRepository : WorkoutQueries, WorkoutCommands, WorkoutInserter, RunSessionCreator

/** Drops the sub-millisecond part that no Room time column can keep. */
internal fun Instant.toStoredPrecision(): Instant =
  Instant.fromEpochMilliseconds(toEpochMilliseconds())

/** Applies [toStoredPrecision] to the time of one edit. */
internal fun Edit.toStoredPrecision(): Edit = copy(at = at.toStoredPrecision())

/** Applies [toStoredPrecision] to a record and to the times of all its edits. */
internal fun WorkoutRecord.toStoredPrecision(): WorkoutRecord =
  copy(
    createdAt = createdAt.toStoredPrecision(),
    completedAt = completedAt?.toStoredPrecision(),
    startedAt = startedAt?.toStoredPrecision(),
    edits = edits.map { it.toStoredPrecision() },
  )

/**
 * Decodes the history slice of an F15 import file. Normalizing at this boundary keeps the records
 * passed to [WorkoutCommands.replaceAll] identical to the ones the repository stores and exports.
 * Public so the F15 import can live in another module.
 */
fun decodeImportedRecords(json: String): List<WorkoutRecord> =
  DbJson.decodeFromString<List<WorkoutRecord>>(json).map { it.toStoredPrecision() }
