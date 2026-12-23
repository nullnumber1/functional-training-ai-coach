package com.nullnumber1.aifit.core.data.workout

import com.nullnumber1.aifit.core.data.db.DbJson
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.DebriefFacts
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

  /** Completed workouts whose debrief facts are still waiting for extraction (F19). */
  suspend fun pendingDebrief(): List<WorkoutRecord> =
    throw UnsupportedOperationException("Pending debriefs need a workout store")

  /** All workouts, oldest first (export, F15). */
  suspend fun all(): List<WorkoutRecord>

  /**
   * Display names of places by id (F17). Implementers that have no place store report no names;
   * callers fall back to the id.
   */
  fun observePlaceNames(): Flow<Map<String, String>> = flowOf(emptyMap())

  /**
   * Types of places by id, paired with [observePlaceNames] for the UI display rule. Implementers
   * without a place store report no types; callers then show the stored name unchanged.
   */
  fun observePlaceTypes(): Flow<Map<String, PlaceType>> = flowOf(emptyMap())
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

  /**
   * Starts a generated workout; starting the one in progress again changes nothing. Fails and
   * changes nothing while another workout is in progress (F7).
   */
  suspend fun start(id: String)

  suspend fun markBlockCompleted(id: String, blockIndex: Int)

  /** Upserts a logged set by (block, item, set) (F8). */
  suspend fun logSet(id: String, log: SetLog)

  /** Upserts a metcon result by block (F8). */
  suspend fun saveMetconResult(id: String, result: MetconResult)

  suspend fun complete(id: String, feedback: Feedback, at: Instant)

  suspend fun cancel(id: String)

  /**
   * Reopens an in-progress workout at its first block: drops its logged sets, metcon results and
   * debrief draft and clears completed blocks (F7, #372). Plan and edits stay untouched. Fails and
   * changes nothing while another workout is in progress, because the workout could not be started
   * again.
   */
  suspend fun restart(id: String)

  /** Removes one workout; child rows go with it by ON DELETE CASCADE (#403). */
  suspend fun delete(id: String)

  /** Replaces the whole history with [records] in one transaction (import, F15). */
  suspend fun replaceAll(records: List<WorkoutRecord>)
}

/**
 * The unsaved summary form of one workout: effort, block marks and the note (F19). [revision] grows
 * with every change, so of two copies of one form the newer is known without a clock.
 */
data class DebriefDraft(
  val effort: Int? = null,
  val howItWent: String = "",
  val blockRatings: Map<Int, BlockRating> = emptyMap(),
  val revision: Long = 0,
)

/**
 * Facts written into a workout's history after the debrief (F7, F19). Kept apart from
 * [WorkoutCommands] so each interface stays within the detekt function-count limit. Every method
 * that writes facts replaces all facts of one workout in a single transaction and stamps the origin
 * itself.
 */
interface DebriefCommands {
  /**
   * Completes with feedback and no facts, leaving the debrief pending for offline extraction (F19).
   */
  suspend fun completePendingDebrief(id: String, feedback: Feedback, at: Instant): Unit =
    throw UnsupportedOperationException("Offline debrief completion is not supported")

  /** Saves the rounds and time a timed block's timer measured as a timer draft (F7). */
  suspend fun saveTimerDraft(id: String, result: MetconResult): Unit =
    throw UnsupportedOperationException("Timer drafts need a fact store")

  /** Replaces all facts of an in-progress workout with extracted debrief facts (F19). */
  suspend fun saveDebriefFacts(id: String, facts: DebriefFacts): Unit =
    throw UnsupportedOperationException("Debrief facts need a fact store")

  /**
   * Writes facts of a completed workout whose debrief was pending and clears the flag. This is the
   * only write path after completion; the offline task uses it on the next connected start (F19).
   */
  suspend fun savePendingDebriefFacts(id: String, facts: DebriefFacts): Unit =
    throw UnsupportedOperationException("Pending debrief facts need a fact store")

  /**
   * The form the user left on the summary of workout [id], or null when there is none (F19).
   * Implementers without a draft store keep none.
   */
  suspend fun debriefDraft(id: String): DebriefDraft? = null

  /**
   * Keeps the form of an in-progress workout until it is completed, cancelled, restarted or
   * deleted. A late write for any other workout changes nothing, so it cannot bring a removed draft
   * back.
   */
  suspend fun saveDebriefDraft(id: String, draft: DebriefDraft) = Unit
}

/** Starting a run without generation uses its own insert path (F18). */
interface RunSessionCreator {
  /**
   * Stores a run session as in progress, without a prompt, and never cancels a generated workout
   * the owner may still want to do. Fails and stores nothing while another workout is in progress
   * (F7).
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
interface WorkoutRepository :
  WorkoutQueries, WorkoutCommands, DebriefCommands, WorkoutInserter, RunSessionCreator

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
