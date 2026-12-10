package com.nullnumber1.aifit.core.data.journal

import com.nullnumber1.aifit.core.data.db.CoachJournalDao
import com.nullnumber1.aifit.core.data.db.CoachJournalEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [CoachJournalRepository] backed by Room v1. Ordering comes from [CoachJournalDao]. */
class RoomCoachJournalRepository(private val dao: CoachJournalDao) : CoachJournalRepository {
  override fun observeLatest(): Flow<CoachJournalEntry?> =
    dao.observeLatest().map { entity -> entity?.toEntry() }

  override suspend fun latest(): CoachJournalEntry? = dao.latest()?.toEntry()

  override suspend fun save(entry: CoachJournalEntry): Unit = dao.insert(listOf(entry.toEntity()))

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
