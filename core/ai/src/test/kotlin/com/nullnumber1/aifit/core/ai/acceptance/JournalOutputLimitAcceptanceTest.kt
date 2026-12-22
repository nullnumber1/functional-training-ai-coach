package com.nullnumber1.aifit.core.ai.acceptance

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeEquipmentPool
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.ai.usecase.FakeWorkouts
import com.nullnumber1.aifit.core.ai.usecase.JOURNAL_EVERY_COMPLETED
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.ai.usecase.KEY
import com.nullnumber1.aifit.core.ai.usecase.UpdateCoachJournal
import com.nullnumber1.aifit.core.ai.usecase.catalog
import com.nullnumber1.aifit.core.ai.usecase.fixedClock
import com.nullnumber1.aifit.core.ai.usecase.zone
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

private const val JOURNAL_ANSWER = """{"journal":"A synthetic journal."}"""

private class JournalStore(private val initial: CoachJournalEntry? = null) :
  CoachJournalRepository {
  val saved = mutableListOf<CoachJournalEntry>()

  override fun observeLatest(): Flow<CoachJournalEntry?> = flowOf(saved.lastOrNull() ?: initial)

  override suspend fun latest(): CoachJournalEntry? = saved.lastOrNull() ?: initial

  override suspend fun <T> latestWith(read: suspend () -> T): Pair<CoachJournalEntry?, T> =
    latest() to read()

  override suspend fun save(entry: CoachJournalEntry) {
    saved += entry
  }

  override suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>) {
    saved += entry
  }

  override suspend fun all(): List<CoachJournalEntry> = saved.toList()

  override suspend fun replaceAll(entries: List<CoachJournalEntry>) = error("not used")
}

private fun journalUpdater(
  client: ChatClient,
  store: JournalStore = JournalStore(),
  schemaSupport: SchemaSupportCache = SchemaSupportCache(),
): UpdateCoachJournal =
  UpdateCoachJournal(
    FakeSettings(limitAi, KEY),
    FakeWorkouts((0 until JOURNAL_EVERY_COMPLETED).map(::completedWorkout), mutableListOf()),
    store,
    FakeCatalog(catalog),
    FakeEquipmentPool(),
    ChatClientProvider { client },
    fixedClock,
    zone,
    schemaSupport,
  )

/**
 * Acceptance tests of #719 for the coach journal: the rewrite asks for 8192 output tokens on the
 * primary path, on the schema-in-prompt fallback, and it sends exactly one request when the
 * connection drops. The journal has no repair request: one rejected answer is one failure.
 */
class JournalOutputLimitAcceptanceTest {

  @Test
  fun `journal sends 8192 tokens`() = runTest {
    val client = RecordingChatClient(answer(JOURNAL_ANSWER))

    assertEquals(JournalOutcome.Updated, journalUpdater(client).updateIfDue())

    val request = client.sent.single()
    assertEquals(8192, request.maxTokens)
    assertEquals("coach_journal", request.schemaName)
    assertTrue(request.withResponseFormat)
    assertEquals(2, request.messages.size)
  }

  @Test
  fun `journal fallback without response format sends 8192 tokens`() = runTest {
    val client =
      RecordingChatClient(
        AiResult.Failure(AiError.Http(400, "response_format not supported")),
        answer(JOURNAL_ANSWER),
      )

    assertEquals(JournalOutcome.Updated, journalUpdater(client).updateIfDue())

    assertEquals(listOf(8192, 8192), client.sent.map { it.maxTokens })
    assertTrue(client.sent[0].withResponseFormat)
    assertFalse(client.sent[1].withResponseFormat)
  }

  @Test
  fun `a dropped journal request sends exactly one request`() = runTest {
    val client = RecordingChatClient(AiResult.Failure(AiError.Network("synthetic offline")))

    journalUpdater(client).updateIfDue()

    assertEquals(1, client.sent.size)
    assertEquals(8192, client.sent.single().maxTokens)
  }
}
