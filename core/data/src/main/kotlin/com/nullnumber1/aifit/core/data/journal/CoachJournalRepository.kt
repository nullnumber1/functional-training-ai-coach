package com.nullnumber1.aifit.core.data.journal

import kotlinx.coroutines.flow.Flow

/** Storage of the coach journal: every rewrite is kept, the newest one is current. */
interface CoachJournalRepository {
  fun observeLatest(): Flow<CoachJournalEntry?>

  /** Entry with the greatest `createdAt`, or `null` when the journal is empty. */
  suspend fun latest(): CoachJournalEntry?

  /** Appends a new entry; older entries stay in the history. */
  suspend fun save(entry: CoachJournalEntry)

  /** Every entry in ascending `createdAt` order (export, F15). */
  suspend fun all(): List<CoachJournalEntry>

  /** Replaces the whole history in one transaction (import, F15). */
  suspend fun replaceAll(entries: List<CoachJournalEntry>)
}
