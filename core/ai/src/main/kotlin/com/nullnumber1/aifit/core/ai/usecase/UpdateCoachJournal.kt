package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.MAX_OUTPUT_TOKENS
import com.nullnumber1.aifit.core.ai.context.HistorySummaryRenderer
import com.nullnumber1.aifit.core.ai.context.TokenEstimator
import com.nullnumber1.aifit.core.ai.context.WorkoutDigestRenderer
import com.nullnumber1.aifit.core.ai.prompt.JournalPrompts
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.structured.extractJsonObject
import com.nullnumber1.aifit.core.ai.structured.isSchemaUnsupported
import com.nullnumber1.aifit.core.ai.structured.withSchemaInPrompt
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import com.nullnumber1.aifit.core.model.withMergedIds
import java.time.Clock
import java.time.ZoneId
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Number of newly completed workouts that triggers one journal rewrite (owner's calibration). */
const val JOURNAL_EVERY_COMPLETED = 5

private const val SCHEMA_NAME = "coach_journal"
private const val MAX_JOURNAL_CHARS = 4000

/** Result of one journal update attempt. */
sealed interface JournalOutcome {
  data object Updated : JournalOutcome

  data object NotDue : JournalOutcome

  data object NotConfigured : JournalOutcome

  data class Failed(val kind: AiFailureKind) : JournalOutcome
}

/** Rewrites the coach journal when enough new completed workouts have accumulated (§5.3). */
fun interface CoachJournalUpdater {
  suspend fun updateIfDue(): JournalOutcome
}

/** Strict response root: the schema sent to the model is generated from this class. */
@Serializable internal data class JournalAnswer(val journal: String)

/**
 * Rewrites the coach journal in batches bounded by the configured token budget. Every batch carries
 * the previous journal (including the one from the preceding batch), the exact layer-2 aggregates
 * and at most [JOURNAL_EVERY_COMPLETED] digests, oldest first. A rejected answer is not repaired:
 * the already saved batches stay, and the next scheduled attempt sees the remaining workouts.
 * Concurrent callers are serialized, so one due history produces one sequence of rewrites.
 */
class UpdateCoachJournal(
  private val settings: SettingsRepository,
  private val workouts: WorkoutRepository,
  private val journal: CoachJournalRepository,
  private val catalog: CatalogRepository,
  private val equipmentPool: EquipmentPoolRepository,
  private val clients: ChatClientProvider,
  private val clock: Clock,
  private val zone: ZoneId,
  private val schemaSupport: SchemaSupportCache = SchemaSupportCache.processWide,
) : CoachJournalUpdater {
  private val schema = JsonSchema.of(JournalAnswer.serializer())
  private val json = Json { ignoreUnknownKeys = false }
  private val mutex = Mutex()

  override suspend fun updateIfDue(): JournalOutcome = mutex.withLock {
    val ai = settings.ai.first()
    val key = settings.apiKey()?.takeIf { it.isNotBlank() }
    if (key == null || ai.baseUrl.isBlank() || ai.model.isBlank()) {
      JournalOutcome.NotConfigured
    } else {
      // One transaction supplies the covered count and the records: a workout completed or deleted
      // between two reads would otherwise leave a new workout out of the journal forever.
      val (latest, completed) = journal.latestWith { workouts.recent(Int.MAX_VALUE) }
      val covered = minOf(latest?.coveredCompletedCount ?: 0, completed.size)
      // A count above the history is stale after old deletions. The corrected one is stored:
      // recomputed on every call, it would swallow each new workout until the history caught up.
      if (latest != null && covered < latest.coveredCompletedCount) {
        journal.saveCovering(
          latest.copy(coveredCompletedCount = covered),
          completed.oldestIds(covered),
        )
      }
      val newCount = completed.size - covered
      if (newCount < JOURNAL_EVERY_COMPLETED) JournalOutcome.NotDue
      else rewrite(ai, key, latest?.text, completed, newCount)
    }
  }

  private suspend fun rewrite(
    ai: AiSettings,
    key: String,
    previousText: String?,
    completed: List<WorkoutRecord>,
    newCount: Int,
  ): JournalOutcome {
    val patternsById = catalog.all().associate { it.id.value to it.pattern }.withMergedIds()
    val now = clock.instant()
    val today = now.atZone(zone).toLocalDate()
    val placeNames = workouts.observePlaceNames().first()
    val customNames = equipmentPool.custom().associate { it.id to it.name }
    val summary =
      HistorySummaryCalculator.calculate(completed, patternsById, zone, today, placeNames)
    val summaryText = HistorySummaryRenderer.render(summary)
    val digests =
      completed.take(newCount).asReversed().map {
        WorkoutDigestRenderer.render(it, zone, placeNames, customNames)
      }
    val batches = partition(summaryText, digests, ai.tokenBudget)
    val client = clients.get(AiConfig(ai.baseUrl, ai.model, key))
    var previous = previousText
    var covered = completed.size - newCount
    var result: JournalOutcome = JournalOutcome.Updated
    var withResponseFormat = !schemaSupport.isUnsupported(ai.baseUrl, ai.model)
    for (batch in batches) {
      val messages =
        listOf(
          ChatMessage(ChatRole.SYSTEM, JournalPrompts.system(JournalPrompts.CURRENT)),
          ChatMessage(ChatRole.USER, JournalPrompts.user(previous, summaryText, batch)),
        )
      var answer =
        if (withResponseFormat) {
          client.complete(messages, schema, SCHEMA_NAME, MAX_OUTPUT_TOKENS)
        } else {
          client.completeText(messages.withSchemaInPrompt(schema), MAX_OUTPUT_TOKENS)
        }
      if (withResponseFormat && answer is AiResult.Failure && isSchemaUnsupported(answer.error)) {
        schemaSupport.markUnsupported(ai.baseUrl, ai.model)
        withResponseFormat = false
        answer = client.completeText(messages.withSchemaInPrompt(schema), MAX_OUTPUT_TOKENS)
      }
      result =
        when (answer) {
          is AiResult.Failure -> JournalOutcome.Failed(answer.error.failureKind())
          is AiResult.Success -> {
            // One bad answer is one InvalidAnswer: no repair request and no partial rewrite (§5.2).
            val text = decode(answer.value.content, withResponseFormat)
            if (text == null) {
              JournalOutcome.Failed(AiFailureKind.InvalidAnswer)
            } else {
              val at = Instant.fromEpochMilliseconds(now.toEpochMilli())
              covered += batch.size
              // The history was read before the request; the ids let the store leave out the
              // workouts deleted since then.
              journal.saveCovering(
                CoachJournalEntry(text, at, covered),
                completed.oldestIds(covered),
              )
              previous = text
              JournalOutcome.Updated
            }
          }
        }
      if (result is JournalOutcome.Failed) break
    }
    return result
  }

  /**
   * Builds sequential batches of at most [JOURNAL_EVERY_COMPLETED] digests that fit [tokenBudget].
   * The estimate reserves [MAX_JOURNAL_CHARS] for the previous journal: every batch after the first
   * carries the journal rewritten by the preceding batch, so the initial text is not
   * representative. A digest too large for the budget alone is still sent by itself: dropping it
   * would mark its workout as covered without ever mentioning it in the journal.
   */
  private fun partition(
    summary: String,
    digests: List<String>,
    tokenBudget: Int,
  ): List<List<String>> {
    val system = JournalPrompts.system(JournalPrompts.CURRENT)
    val worstPreviousJournal = "j".repeat(MAX_JOURNAL_CHARS)
    fun fits(batch: List<String>): Boolean =
      TokenEstimator.estimate(
        system + JournalPrompts.user(worstPreviousJournal, summary, batch),
      ) <= tokenBudget
    val batches = mutableListOf<List<String>>()
    var batch = listOf<String>()
    for (digest in digests) {
      if (batch.isNotEmpty() && (batch.size == JOURNAL_EVERY_COMPLETED || !fits(batch + digest))) {
        batches += batch
        batch = emptyList()
      }
      batch = batch + digest
    }
    if (batch.isNotEmpty()) batches += batch
    return batches
  }

  /** Trims the answer and rejects an empty or over-long journal before it is saved. */
  private fun decode(content: String, withResponseFormat: Boolean): String? = runCatching {
    val text = if (withResponseFormat) content else extractJsonObject(content)
    json.decodeFromString<JournalAnswer>(text).journal.trim()
  }
    .getOrNull()
    ?.takeIf { it.isNotEmpty() && it.length <= MAX_JOURNAL_CHARS }
}

/** Ids of the [count] oldest workouts of a list ordered by the latest completion first. */
private fun List<WorkoutRecord>.oldestIds(count: Int): Set<String> =
  takeLast(count).mapTo(mutableSetOf()) { it.id }
