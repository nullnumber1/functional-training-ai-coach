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
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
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
import dev.zacsweers.metro.createGraphFactory
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.ZoneId
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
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

private const val RACE_START_MS = 1_796_000_000_000L
private const val RACE_DAY_MS = 86_400_000L
private const val COVERED = 10
private const val WAITING = 6

/**
 * Acceptance tests of #673: the history changes right after the first read of a journal update. The
 * storage is the real one of the app graph; only the provider and the settings are synthetic.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class JournalReadRaceAcceptanceTest {
  private val graph =
    createGraphFactory<AppGraph.Factory>()
      .create(ApplicationProvider.getApplicationContext<Application>())
  private val model = RaceModel()
  private val race = ReadRace()
  private val raceZone = ZoneId.of("UTC")
  private val updater =
    UpdateCoachJournal(
      settings = raceSettings(),
      workouts = race.watch<WorkoutRepository>(graph.workouts),
      journal = race.watch<CoachJournalRepository>(graph.coachJournal),
      catalog = graph.catalog,
      equipmentPool = graph.equipmentPool,
      clients = ChatClientProvider { model },
      clock =
        Clock.fixed(
          java.time.Instant.ofEpochMilli(RACE_START_MS + 100 * RACE_DAY_MS),
          raceZone,
        ),
      zone = raceZone,
      schemaSupport = SchemaSupportCache(),
    )
  private var created = 0

  @Test
  fun `deleting a covered workout does not hide a waiting one`() = runTest {
    val covered = completeCovered()
    val waiting = completeMany(WAITING)
    race.afterFirstRead = { graph.workouts.delete(covered[3].id) }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(titles(waiting), model.requests.flatten())
    assertCountIsHistory(COVERED + WAITING - 1)
  }

  @Test
  fun `deleting every covered workout sends every waiting one`() = runTest {
    val covered = completeCovered()
    val waiting = completeMany(WAITING)
    race.afterFirstRead = { covered.forEach { graph.workouts.delete(it.id) } }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(titles(waiting), model.requests.flatten())
    assertCountIsHistory(WAITING)
  }

  @Test
  fun `the request cut by process death starts with the oldest waiting workout`() = runTest {
    val covered = completeCovered()
    val waiting = completeMany(WAITING)
    race.afterFirstRead = { graph.workouts.delete(covered[3].id) }
    model.duringRequest = {
      currentCoroutineContext().cancel()
      awaitCancellation()
    }
    launch { updater.updateIfDue() }.join()
    model.duringRequest = {}
    assertEquals(listOf(titles(waiting).take(JOURNAL_EVERY_COMPLETED)), model.requests)

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(titles(waiting), model.requests.drop(1).flatten())
    assertCountIsHistory(COVERED + WAITING - 1)
  }

  @Test
  fun `a failed request after the deletion leaves every waiting workout for the next one`() =
    runTest {
      val covered = completeCovered()
      val waiting = completeMany(WAITING)
      race.afterFirstRead = { graph.workouts.delete(covered[3].id) }
      model.failures = 1

      assertIs<JournalOutcome.Failed>(updater.updateIfDue())
      assertEquals(listOf(titles(waiting).take(JOURNAL_EVERY_COMPLETED)), model.requests)
      assertEquals(JournalOutcome.Updated, updater.updateIfDue())

      assertEquals(titles(waiting), model.requests.drop(1).flatten())
      assertCountIsHistory(COVERED + WAITING - 1)
    }

  @Test
  fun `two concurrent updates with a deletion send each waiting workout once`() = runTest {
    val covered = completeCovered()
    val waiting = completeMany(WAITING)
    race.afterFirstRead = { graph.workouts.delete(covered[3].id) }

    val outcomes = List(2) { async { updater.updateIfDue() } }.awaitAll()

    assertEquals(listOf(JournalOutcome.Updated, JournalOutcome.NotDue), outcomes)
    assertEquals(titles(waiting), model.requests.flatten())
    assertCountIsHistory(COVERED + WAITING - 1)
  }

  @Test
  fun `deleting a waiting workout sends the others once and no covered one`() = runTest {
    completeCovered()
    val waiting = completeMany(WAITING)
    val deleted = waiting[2]
    race.afterFirstRead = { graph.workouts.delete(deleted.id) }

    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    // The deleted one may still be sent when it was read before the deletion.
    assertEquals(titles(waiting - deleted), model.requests.flatten() - deleted.title)
    assertCountIsHistory(COVERED + WAITING - 1)
  }

  @Test
  fun `a workout completed at that moment is sent now or by the next update`() = runTest {
    completeCovered()
    val waiting = completeMany(WAITING).toMutableList()
    race.afterFirstRead = { waiting += complete() }
    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    waiting += completeMany(JOURNAL_EVERY_COMPLETED)
    assertEquals(JournalOutcome.Updated, updater.updateIfDue())

    assertEquals(titles(waiting), model.requests.flatten())
    assertCountIsHistory(COVERED + WAITING + 1 + JOURNAL_EVERY_COMPLETED)
  }

  @Test
  fun `a backup imported at that moment keeps the count within the history`() = runTest {
    completeCovered()
    val backup = graph.backup.export()
    completeMany(WAITING)
    race.afterFirstRead = { assertIs<ImportResult.Imported>(graph.backup.import(backup)) }

    updater.updateIfDue()

    assertTrue(race.happened, "setup: the import ran")
    assertEquals(COVERED, graph.workouts.completedCount())
    val stored = storedCount() ?: 0
    assertTrue(stored <= COVERED, "the journal covers $stored of $COVERED workouts")
  }

  private suspend fun assertCountIsHistory(expected: Int) {
    assertTrue(race.happened, "setup: the history changed")
    assertEquals(expected, graph.workouts.completedCount(), "setup: completed workouts")
    assertEquals(expected, storedCount(), "covered workouts")
  }

  private suspend fun storedCount(): Int? = graph.coachJournal.latest()?.coveredCompletedCount

  private suspend fun completeCovered(): List<RaceWorkout> {
    val workouts = completeMany(COVERED)
    val at = Instant.fromEpochMilliseconds(RACE_START_MS)
    graph.coachJournal.save(CoachJournalEntry("Earlier journal.", at, COVERED))
    return workouts
  }

  private suspend fun completeMany(count: Int): List<RaceWorkout> = List(count) { complete() }

  /** Completes one more workout, a day after the previous one. */
  private suspend fun complete(): RaceWorkout {
    val at = Instant.fromEpochMilliseconds(RACE_START_MS + ++created * RACE_DAY_MS)
    val title = "Session ${created.toString().padStart(2, '0')}"
    val id = graph.workouts.createGenerated(racePlan(title), null, 1, at)
    graph.workouts.complete(id, Feedback(6, null, emptyMap()), at)
    return RaceWorkout(id, title)
  }

  private fun titles(workouts: List<RaceWorkout>): List<String> = workouts.map { it.title }
}

private data class RaceWorkout(val id: String, val title: String)

private fun racePlan(title: String): WorkoutPlan {
  val squat = Item("Barbell_Squat", null, 3, 8, null, null, null, null, 90, null)
  val timer = TimerSpec(null, null, null, null, null, null)
  val block = Block(BlockKind.Strength, BlockFormat.Sets, timer, listOf(squat), null)
  return WorkoutPlan(title, "Synthetic plan.", 40, listOf(block))
}

/**
 * Runs [afterFirstRead] once, between the first and the second suspending call that the updater
 * makes to the watched repositories, whatever these calls are.
 */
private class ReadRace {
  var afterFirstRead: suspend () -> Unit = {}
  var happened = false
    private set

  private var calls = 0

  inline fun <reified T : Any> watch(target: T): T = watch(T::class.java, target)

  fun <T : Any> watch(type: Class<T>, target: T): T {
    val proxy =
      Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
        val arguments: Array<out Any?> = args ?: emptyArray<Any?>()
        val caller = arguments.lastOrNull() as? Continuation<*>
        if (caller == null) call(target, method, arguments)
        else suspending(target, method, arguments.copyOfRange(0, arguments.size - 1), caller)
      }
    return type.cast(proxy) ?: error("no proxy")
  }

  private fun suspending(
    target: Any,
    method: Method,
    arguments: Array<out Any?>,
    caller: Continuation<*>,
  ): Any? {
    val block: suspend () -> Any? = {
      if (++calls == 2) {
        afterFirstRead()
        happened = true
      }
      suspendCoroutineUninterceptedOrReturn { next ->
        call(target, method, arrayOf(*arguments, next))
      }
    }
    // The compiled method takes the continuation of its own result type.
    @Suppress("UNCHECKED_CAST")
    return block.startCoroutineUninterceptedOrReturn(caller as Continuation<Any?>)
  }

  private fun call(target: Any, method: Method, arguments: Array<out Any?>): Any? =
    try {
      method.invoke(target, *arguments)
    } catch (failure: InvocationTargetException) {
      throw failure.targetException
    }
}

/** Synthetic provider: records the workout titles of each request in the order they were sent. */
private class RaceModel : ChatClient {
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

private fun raceSettings(): SettingsRepository {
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
