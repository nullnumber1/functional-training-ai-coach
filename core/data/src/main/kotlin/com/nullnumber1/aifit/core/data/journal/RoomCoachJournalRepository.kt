package com.nullnumber1.aifit.core.data.journal

import androidx.room.withTransaction
import com.nullnumber1.aifit.core.data.db.AifitDatabase
import com.nullnumber1.aifit.core.data.db.CoachJournalDao
import com.nullnumber1.aifit.core.data.db.CoachJournalEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [CoachJournalRepository] backed by Room v1. Ordering comes from [CoachJournalDao]. */
class RoomCoachJournalRepository(private val db: AifitDatabase) : CoachJournalRepository {
  private val dao = db.coachJournalDao()

  override fun observeLatest(): Flow<CoachJournalEntry?> =
    dao.observeLatest().map { entity -> entity?.toEntry() }

  override suspend fun latest(): CoachJournalEntry? = dao.latest()?.toEntry()

  override suspend fun <T> latestWith(read: suspend () -> T): Pair<CoachJournalEntry?, T> =
    db.withTransaction {
      val result = read()
      latest() to result
    }

  override suspend fun save(entry: CoachJournalEntry): Unit = dao.insert(listOf(entry.toEntity()))

  override suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>) =
    db.withTransaction {
      // Intersected here, not with an IN list: a long history would exceed the parameter limit.
      val covered = db.workoutDao().completedIds().count { it in workoutIds }
      save(entry.copy(coveredCompletedCount = covered))
    }

  override suspend fun all(): List<CoachJournalEntry> = dao.all().map { it.toEntry() }

  override suspend fun replaceAll(entries: List<CoachJournalEntry>): Unit =
    dao.replaceAll(entries.map { it.toEntity() })
}

private fun CoachJournalEntity.toEntry(): CoachJournalEntry =
  CoachJournalEntry(text, createdAt, coveredCompletedCount)

private fun CoachJournalEntry.toEntity(): CoachJournalEntity =
  CoachJournalEntity(
    text = text,
    createdAt = createdAt,
    coveredCompletedCount = coveredCompletedCount,
  )
