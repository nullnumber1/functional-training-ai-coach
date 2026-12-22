package com.nullnumber1.aifit.core.data.journal

import kotlinx.coroutines.flow.Flow

/** Storage of the coach journal: every rewrite is kept, the newest one is current. */
interface CoachJournalRepository {
  fun observeLatest(): Flow<CoachJournalEntry?>

  /** Entry with the greatest `createdAt`, or `null` when the journal is empty. */
  suspend fun latest(): CoachJournalEntry?

  /** Appends a new entry; older entries stay in the history. */
  suspend fun save(entry: CoachJournalEntry)

  /**
   * Appends [entry], which covers the completed workouts [workoutIds]. The stored count is the
   * number of them that are still completed at the moment of the write, not the count of [entry]: a
   * workout may be deleted while the text is being written.
   */
  suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>)

  /** Every entry in ascending `createdAt` order (export, F15). */
  suspend fun all(): List<CoachJournalEntry>

  /** Replaces the whole history in one transaction (import, F15). */
  suspend fun replaceAll(entries: List<CoachJournalEntry>)
}
