package com.nullnumber1.aifit.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Queries behind `CoachJournalRepository` (#59). Entries are kept; the newest one is current. */
@Dao
interface CoachJournalDao {
  /** `observeLatest`. */
  @Query("SELECT * FROM coach_journal ORDER BY created_at DESC, id DESC LIMIT 1")
  fun observeLatest(): Flow<CoachJournalEntity?>

  /** `latest`. */
  @Query("SELECT * FROM coach_journal ORDER BY created_at DESC, id DESC LIMIT 1")
  suspend fun latest(): CoachJournalEntity?

  /** `all` (export): oldest first. */
  @Query("SELECT * FROM coach_journal ORDER BY created_at ASC, id ASC")
  suspend fun all(): List<CoachJournalEntity>

  /** `save`, `replaceAll`. */
  @Insert suspend fun insert(entries: List<CoachJournalEntity>)

  /** `WorkoutRepository.delete`: corrects the coverage of one entry, its text stays. */
  @Query("UPDATE coach_journal SET covered_completed_count = :count WHERE id = :id")
  suspend fun setCoveredCount(id: Long, count: Int)

  /** `replaceAll` (import, F15): history is swapped in one transaction. */
  @Transaction
  suspend fun replaceAll(entries: List<CoachJournalEntity>) {
    deleteAll()
    insert(entries)
  }

  @Query("DELETE FROM coach_journal") suspend fun deleteAll()
}
