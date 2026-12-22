package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.PendingDebriefProcessor
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Extracts the facts of completed workouts whose debrief was saved without a key or connection
 * (F19). Runs on app start and when connectivity returns, without a notification or follow-up
 * turns. A failed extraction leaves the workout pending for the next attempt; nothing is written
 * until the whole answer passes validation. [invoke] works through the post-completion write path,
 * so a finished workout's status and feedback never change.
 */
class ProcessPendingDebriefs(
  private val workouts: WorkoutRepository,
  private val settings: SettingsRepository,
  private val catalog: CatalogRepository,
  private val clients: ChatClientProvider,
  private val network: NetworkStatus = AlwaysOnline,
) : PendingDebriefProcessor {
  private val mutex = Mutex()

  /** Processes every pending workout once; returns how many now have facts. */
  suspend operator fun invoke(): Int = mutex.withLock {
    safe {
      val setup = ready() ?: return@safe 0
      var written = 0
      workouts.pendingDebrief().forEach { record ->
        if (safe { process(record, setup) } == true) written++
      }
      written
    } ?: 0
  }

  /** One workout from History detail; returns false when it stays pending. */
  override suspend fun processOne(id: String): Boolean = mutex.withLock {
    safe {
      val setup = ready() ?: return@safe false
      val record = workouts.pendingDebrief().firstOrNull { it.id == id } ?: return@safe false
      process(record, setup)
    } ?: false
  }

  /**
   * A failing setup, read or extraction must leave the workout pending without ending the app's
   * connectivity collector; only cancellation propagates.
   */
  private suspend fun <T> safe(block: suspend () -> T): T? =
    try {
      block()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      null
    }

  private suspend fun ready(): Ready? =
    if (!network.online.first()) {
      null
    } else {
      val ai = settings.ai.first()
      val key = settings.apiKey()?.takeIf { it.isNotBlank() }
      if (key != null && ai.baseUrl.isNotBlank() && ai.model.isNotBlank()) Ready(ai, key) else null
    }

  private suspend fun process(record: WorkoutRecord, setup: Ready): Boolean {
    val language = catalog.language()
    val names =
      catalog.texts(language).mapValues { (_, text) ->
        text.nameLocal.ifBlank { text.nameEnglish }
      }
    val feedback = record.feedback
    val input =
      DebriefInput(
        plan = record.plan,
        exchange =
          DebriefExchange(
            text = feedback?.howItWent.orEmpty(),
            turns = feedback?.followUp.orEmpty().map { DebriefTurn(it.question, it.answer) },
          ),
        metconDrafts = record.metconResults.filter { it.source == FactSource.Timer },
        runElapsedSec =
          record.setLogs
            .filter { it.source == FactSource.Timer && it.timeSec != null && it.distanceM == null }
            .maxOfOrNull { it.timeSec ?: 0 },
        language = language,
        exerciseNames = names,
      )
    val client = clients.get(AiConfig(setup.ai.baseUrl, setup.ai.model, setup.key))
    val outcome = DebriefRequest(client, setup.ai.baseUrl, setup.ai.model)(input, noFollowUp = true)
    if (outcome !is DebriefOutcome.Success) return false
    workouts.savePendingDebriefFacts(record.id, outcome.result.toFacts(record.plan))
    return true
  }

  private data class Ready(val ai: AiSettings, val key: String)
}
