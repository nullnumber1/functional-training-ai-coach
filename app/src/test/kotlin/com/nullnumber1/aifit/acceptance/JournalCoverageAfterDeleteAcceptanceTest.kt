package com.nullnumber1.aifit.acceptance

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AppGraph
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.JOURNAL_EVERY_COMPLETED
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.ai.usecase.UpdateCoachJournal
import com.nullnumber1.aifit.core.data.backup.ImportResult
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import dev.zacsweers.metro.createGraphFactory
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val START_MS = 1_796_000_000_000L
private const val DAY_MS = 86_400_000L

/**
 * Acceptance tests of #657: a workout is deleted while the model rewrites the coach journal. The
 * storage is the real one of the app graph; only the provider and the settings are synthetic.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class JournalCoverageAfterDeleteAcceptanceTest {
  private val graph =
    createGraphFactory<AppGraph.Factory>()
      .create(ApplicationProvider.getApplicationContext<Application>())
  private val model = JournalModel()
  private val history = CountedHistory(graph.workouts)
  private val updater =
    UpdateCoachJournal(
      settings = journalSettings(),
      workouts = history,
      journal = graph.coachJournal,
      catalog = graph.catalog,
      equipmentPool = graph.equipmentPool,
      clients = ChatClientProvider { model },
      clock = Clock.fixed(java.time.Instant.ofEpochMilli(START_MS + 100 * DAY_MS), utc),
      zone = utc,
      schemaSupport = SchemaSupportCache(),
    )
  private var created = 0

  @Test
  fun `deleting a workout of the batch being sent does not count it`() = runTest {
    val sent = completeMany(5)
    model.duringRequest = { graph.workouts.delete(sent[2].id) }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(4, storedCount())
  }

  @Test
  fun `deleting a workout that an earlier entry covers does not count it`() = runTest {
    val old = completeMany(5)
    cover(5)
    completeMany(5)
    model.duringRequest = { graph.workouts.delete(old[1].id) }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(9, storedCount())
  }

  @Test
  fun `every workout completed after the deletion reaches the next rewrite`() = runTest {
    val sent = completeMany(5)
    model.duringRequest = { graph.workouts.delete(sent[2].id) }
    updater.updateIfDue()
    model.duringRequest = {}

    val new = completeMany(JOURNAL_EVERY_COMPLETED)
    updater.updateIfDue()

    assertEquals(2, model.requests.size, "the new workouts are due")
    assertEquals(new.map { it.title }, model.requests[1])
  }

  @Test
  fun `a deletion during the second batch corrects both entries`() = runTest {
    val sent = completeMany(10)
    model.duringRequest = { if (model.requests.size == 2) graph.workouts.delete(sent[0].id) }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(2, model.requests.size)
    assertEquals(listOf(4, 9), graph.coachJournal.all().map { it.coveredCompletedCount })
  }

  @Test
  fun `a workout completed during the request stays uncovered`() = runTest {
    completeMany(5)
    val new = mutableListOf<Completed>()
    model.duringRequest = { new += complete() }
    updater.updateIfDue()
    model.duringRequest = {}
    assertEquals(5, storedCount())

    new += completeMany(4)
    updater.updateIfDue()

    assertEquals(2, model.requests.size, "the new workouts are due")
    assertEquals(new.map { it.title }, model.requests[1])
  }

  @Test
  fun `a completion does not hide a deletion in the same request`() = runTest {
    val sent = completeMany(5)
    val new = mutableListOf<Completed>()
    model.duringRequest = {
      graph.workouts.delete(sent[0].id)
      new += complete()
    }

    updater.updateIfDue()

    assertEquals(1, new.size)
    assertEquals(4, storedCount())
  }

  @Test
  fun `without a deletion one history read gives the same counts as before`() = runTest {
    val sent = completeMany(12)

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(1, history.reads)
    assertEquals(listOf(5, 10, 12), graph.coachJournal.all().map { it.coveredCompletedCount })
    assertEquals(sent.map { it.title }, model.requests.flatten())
  }

  @Test
  fun `process death after the deletion leaves the corrected count and the rest is sent`() =
    runTest {
      val old = completeMany(5)
      cover(5)
      val new = completeMany(5)
      model.duringRequest = {
        graph.workouts.delete(old[0].id)
        currentCoroutineContext().cancel()
        awaitCancellation()
      }
      launch { updater.updateIfDue() }.join()
      model.duringRequest = {}
      assertEquals(1, model.requests.size)
      assertEquals(listOf(4), graph.coachJournal.all().map { it.coveredCompletedCount })

      updater.updateIfDue()

      assertEquals(2, model.requests.size, "the remaining workouts are due")
      assertEquals(new.map { it.title }, model.requests[1])
      assertEquals(9, storedCount())
    }

  @Test
  fun `a failed request after the deletion saves nothing and the next one covers the rest`() =
    runTest {
      val sent = completeMany(6)
      model.duringRequest = { if (model.requests.size == 1) graph.workouts.delete(sent[3].id) }
      model.failures = 1

      assertIs<JournalOutcome.Failed>(updater.updateIfDue())
      assertEquals(0, graph.coachJournal.all().size)
      assertEquals(JournalOutcome.Updated, updater.updateIfDue())

      assertEquals((sent - sent[3]).map { it.title }, model.requests.drop(1).flatten())
      assertEquals(5, storedCount())
    }

  @Test
  fun `two concurrent updates send each workout once and keep the count true`() = runTest {
    val sent = completeMany(5)
    model.duringRequest = { graph.workouts.delete(sent[4].id) }

    val outcomes = List(2) { async { updater.updateIfDue() } }.awaitAll()

    assertEquals(listOf(JournalOutcome.Updated, JournalOutcome.NotDue), outcomes)
    assertEquals(listOf(sent.map { it.title }), model.requests)
    assertEquals(4, storedCount())
  }

  @Test
  fun `deleting every covered workout leaves a count of zero`() = runTest {
    val sent = completeMany(5)
    model.duringRequest = { sent.forEach { graph.workouts.delete(it.id) } }

    updater.updateIfDue()

    assertEquals(0, storedCount())
  }

  @Test
  fun `an import during the request keeps the count within the restored history`() = runTest {
    completeMany(2)
    val backup = graph.backup.export()
    completeMany(3)
    val imports = mutableListOf<ImportResult>()
    model.duringRequest = { imports += graph.backup.import(backup) }

    updater.updateIfDue()

    assertEquals(1, imports.size)
    assertIs<ImportResult.Imported>(imports.first())
    assertEquals(2, graph.workouts.completedCount())
    assertEquals(2, storedCount())
  }

  private suspend fun storedCount(): Int? = graph.coachJournal.latest()?.coveredCompletedCount

  private suspend fun cover(count: Int) =
    graph.coachJournal.save(
      CoachJournalEntry("Earlier journal.", Instant.fromEpochMilliseconds(START_MS), count),
    )

  private suspend fun completeMany(count: Int): List<Completed> = List(count) { complete() }

  /** Completes one more workout, a day after the previous one. */
  private suspend fun complete(): Completed {
    val at = Instant.fromEpochMilliseconds(START_MS + ++created * DAY_MS)
    val title = "Session ${created.toString().padStart(2, '0')}"
    val id = graph.workouts.createGenerated(journalPlan(title), null, 1, at)
    graph.workouts.complete(id, Feedback(6, null, emptyMap()), at)
    return Completed(id, title)
  }
}

private data class Completed(val id: String, val title: String)

private val utc: ZoneId = ZoneId.of("UTC")

private fun journalPlan(title: String) =
  WorkoutPlan(
    title = title,
    rationale = "Synthetic plan.",
    estimatedMinutes = 40,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items = listOf(Item("Barbell_Squat", null, 3, 8, null, null, null, null, 90, null)),
          note = null,
        ),
      ),
  )

/** Synthetic provider: records the workout titles of each request in the order they were sent. */
private class JournalModel : ChatClient {
  val requests = mutableListOf<List<String>>()
  var duringRequest: suspend () -> Unit = {}

  /** Number of requests that still fail. */
  var failures = 0

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    val workouts = messages.last().content.substringAfter("## Workouts since the last journal")
    requests += Regex("Session \\d\\d").findAll(workouts).map { it.value }.toList()
    duringRequest()
    return if (failures-- > 0) AiResult.Failure(AiError.Timeout)
    else AiResult.Success(ChatCompletion("""{"journal":"Synthetic journal."}""", null, "stop"))
  }

  override fun close() = Unit
}

/** The real history with a count of full reads. */
private class CountedHistory(private val workouts: WorkoutRepository) :
  WorkoutRepository by workouts {
  var reads = 0
    private set

  override suspend fun recent(limit: Int): List<WorkoutRecord> {
    reads++
    return workouts.recent(limit)
  }
}

private fun journalSettings(): SettingsRepository {
  val unused =
    Proxy.newProxyInstance(
      SettingsRepository::class.java.classLoader,
      arrayOf(SettingsRepository::class.java),
    ) { _, method, _ ->
      error("${method.name} is not used by the journal")
    } as SettingsRepository
  return object : SettingsRepository by unused {
    override val ai: Flow<AiSettings> =
      flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 100_000, true))

    override suspend fun apiKey(): String = "synthetic-key"
  }
}
