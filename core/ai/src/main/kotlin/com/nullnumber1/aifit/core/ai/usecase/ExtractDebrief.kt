package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.debrief.BlockFact
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefInput
import com.nullnumber1.aifit.core.ai.debrief.DebriefOutcome
import com.nullnumber1.aifit.core.ai.debrief.DebriefRequest
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.debrief.MissingField
import com.nullnumber1.aifit.core.ai.debrief.RunFact
import com.nullnumber1.aifit.core.ai.debrief.SetFact
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import kotlinx.coroutines.flow.first

/** Outcome of one debrief extraction, ready for the summary screen (F19). */
sealed interface DebriefExtraction {
  /** Facts to review and, when some fields are still unknown, the next follow-up question. */
  data class Extracted(
    val facts: DebriefFacts,
    val question: String?,
    val missing: List<MissingField>,
  ) : DebriefExtraction

  /** No usable key or endpoint: the workout completes with its debrief pending. */
  data object NotConfigured : DebriefExtraction

  /** A network or provider failure after the first send. */
  data class Failed(val kind: AiFailureKind) : DebriefExtraction
}

/** Extracts facts and the next follow-up question from one debrief exchange (F19). */
fun interface DebriefRunner {
  suspend operator fun invoke(exchange: DebriefExchange): DebriefExtraction
}

/**
 * Creates a runner bound to one workout. The plan, drafts and language are workout data, while the
 * settings and client provider are application-wide, so the factory lives in the DI graph.
 */
interface DebriefRunnerFactory {
  fun create(
    plan: WorkoutPlan,
    metconDrafts: List<MetconResult> = emptyList(),
    runElapsedSec: Int? = null,
    language: TextLanguage = TextLanguage.EN,
    exerciseNames: Map<String, String> = emptyMap(),
  ): DebriefRunner
}

/** Reads the AI configuration on every send, so a key added mid-session is picked up. */
class ExtractDebriefFactory(
  private val settings: SettingsRepository,
  private val clients: ChatClientProvider,
) : DebriefRunnerFactory {
  override fun create(
    plan: WorkoutPlan,
    metconDrafts: List<MetconResult>,
    runElapsedSec: Int?,
    language: TextLanguage,
    exerciseNames: Map<String, String>,
  ): DebriefRunner =
    ExtractDebrief(settings, clients, plan, metconDrafts, runElapsedSec, language, exerciseNames)
}

private class ExtractDebrief(
  private val settings: SettingsRepository,
  private val clients: ChatClientProvider,
  private val plan: WorkoutPlan,
  private val metconDrafts: List<MetconResult>,
  private val runElapsedSec: Int?,
  private val language: TextLanguage,
  private val exerciseNames: Map<String, String>,
) : DebriefRunner {
  override suspend operator fun invoke(exchange: DebriefExchange): DebriefExtraction {
    val ai = settings.ai.first()
    val key = settings.apiKey()?.takeIf { it.isNotBlank() }
    if (key == null || ai.baseUrl.isBlank() || ai.model.isBlank()) {
      return DebriefExtraction.NotConfigured
    }
    val client = clients.get(AiConfig(ai.baseUrl, ai.model, key))
    val input = DebriefInput(plan, exchange, metconDrafts, runElapsedSec, language, exerciseNames)
    return when (val outcome = DebriefRequest(client, ai.baseUrl, ai.model)(input)) {
      is DebriefOutcome.Success ->
        DebriefExtraction.Extracted(
          facts = outcome.result.toFacts(),
          question = outcome.result.question,
          missing = outcome.result.missing,
        )
      is DebriefOutcome.Failure -> DebriefExtraction.Failed(outcome.reason.failureKind())
    }
  }
}

/** Turns the structured answer into the facts the repository stores (F19). */
internal fun DebriefResult.toFacts(): DebriefFacts =
  DebriefFacts(
    setLogs = sets.map(SetFact::toSetLog) + runs.map(RunFact::toSetLog),
    metconResults = blocks.map(BlockFact::toMetconResult),
  )

private fun SetFact.toSetLog(): SetLog =
  SetLog(blockIndex, itemIndex, setIndex, kg, reps, timeSec, done, distanceM)

private fun RunFact.toSetLog(): SetLog =
  SetLog(blockIndex, itemIndex, 0, null, null, timeSec, true, distanceM)

private fun BlockFact.toMetconResult(): MetconResult =
  MetconResult(blockIndex, rounds, extraReps, timeSec, cappedOut ?: false)
