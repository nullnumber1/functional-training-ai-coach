package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.ai.structured.StructuredFailureReason
import com.nullnumber1.aifit.core.ai.structured.extractJsonObject
import com.nullnumber1.aifit.core.ai.structured.isSchemaUnsupported
import com.nullnumber1.aifit.core.ai.structured.schemaDialectFor
import com.nullnumber1.aifit.core.ai.structured.withSchemaInPrompt
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val SCHEMA_NAME = "debrief"
private const val MAX_TOKENS = 4096
private const val MAX_RETRIES = 2

/** No more than three follow-up questions in one debrief (F19). */
const val MAX_FOLLOW_UPS = 3

private const val MAX_REPS = 500
private const val MAX_KG = 500.0
private const val MAX_TIME_SEC = 86_400
private const val MAX_DISTANCE_M = 100_000.0
private const val MAX_ROUNDS = 200
private const val MAX_EXTRA_REPS = 2_000

private val MISSING_FIELDS =
  setOf("done", "reps", "kg", "timeSec", "distanceM", "rounds", "extraReps", "cappedOut")

/** Outcome of a debrief extraction, including every completion attempt that was made. */
sealed interface DebriefOutcome {
  data class Success(
    val result: DebriefResult,
    val attempts: Int,
    val usage: Usage,
  ) : DebriefOutcome

  data class Failure(
    val errors: List<String>,
    val reason: StructuredFailureReason,
    val attempts: Int,
    val usage: Usage,
  ) : DebriefOutcome
}

private data class Checked(val result: DebriefResult?, val errors: List<String>)

/**
 * Turns the whole debrief exchange into facts and the next follow-up question (F19). Uses the same
 * client, generated schema, provider dialect, schema-in-prompt fallback, support cache and two
 * repair attempts as workout generation; the answer is decoded from a schema generated out of
 * [DebriefResult], never from a hand-written one.
 */
class DebriefRequest(
  private val client: ChatClient,
  private val baseUrl: String = "",
  private val model: String = "",
  private val schemaSupport: SchemaSupportCache = SchemaSupportCache.processWide,
) {
  private val schema = JsonSchema.of(DebriefResult.serializer(), schemaDialectFor(baseUrl))
  private val json = Json {
    ignoreUnknownKeys = false
    explicitNulls = false
  }

  suspend operator fun invoke(input: DebriefInput): DebriefOutcome {
    val forbidQuestion = input.exchange.turns.size >= MAX_FOLLOW_UPS
    val messages = DebriefMessages.build(input, forbidQuestion)
    var withResponseFormat = !schemaSupport.isUnsupported(baseUrl, model)
    var requestMessages = if (withResponseFormat) messages else messages.withSchemaInPrompt(schema)
    var maxAttempts = MAX_RETRIES + 1
    var lastErrors = emptyList<String>()
    var promptTokens = 0
    var completionTokens = 0
    var attempt = 0
    var outcome: DebriefOutcome? = null

    while (outcome == null && attempt < maxAttempts) {
      attempt++
      val answer =
        if (withResponseFormat) {
          client.completeStream(requestMessages, schema, SCHEMA_NAME, MAX_TOKENS)
        } else {
          client.completeTextStream(requestMessages, MAX_TOKENS)
        }
      when (answer) {
        is AiResult.Failure ->
          if (schemaRejected(answer.error, withResponseFormat)) {
            schemaSupport.markUnsupported(baseUrl, model)
            withResponseFormat = false
            maxAttempts++
            requestMessages = requestMessages.withSchemaInPrompt(schema)
          } else {
            outcome = clientFailure(answer.error, attempt, promptTokens, completionTokens)
          }
        is AiResult.Success -> {
          val used = answer.value.usage ?: Usage(0, 0)
          promptTokens += used.promptTokens
          completionTokens += used.completionTokens
          val parsed = parse(answer.value.content, withResponseFormat)
          val checked =
            if (parsed.result == null) parsed
            else validate(input.plan, parsed.result, forbidQuestion)
          if (checked.result != null && checked.errors.isEmpty()) {
            outcome =
              DebriefOutcome.Success(checked.result, attempt, Usage(promptTokens, completionTokens))
          } else {
            lastErrors = checked.errors
            requestMessages = requestMessages + repairMessages(answer.value.content, lastErrors)
          }
        }
      }
    }
    return outcome
      ?: DebriefOutcome.Failure(
        errors = lastErrors,
        reason = StructuredFailureReason.RetriesExhausted,
        attempts = attempt,
        usage = Usage(promptTokens, completionTokens),
      )
  }

  private fun schemaRejected(error: AiError, withResponseFormat: Boolean): Boolean =
    withResponseFormat && isSchemaUnsupported(error)

  private fun clientFailure(
    error: AiError,
    attempt: Int,
    promptTokens: Int,
    completionTokens: Int,
  ) =
    DebriefOutcome.Failure(
      errors = emptyList(),
      reason = StructuredFailureReason.ClientError(error),
      attempts = attempt,
      usage = Usage(promptTokens, completionTokens),
    )

  private fun parse(content: String, withResponseFormat: Boolean): Checked =
    try {
      val text = if (withResponseFormat) content else extractJsonObject(content)
      Checked(json.decodeFromString<DebriefResult>(text), emptyList())
    } catch (e: SerializationException) {
      Checked(
        null,
        listOf(client.errorDetail("invalid debrief JSON: ${e.message ?: "unknown parsing error"}")),
      )
    }

  private fun repairMessages(rejected: String, errors: List<String>) =
    listOf(
      ChatMessage(role = ChatRole.ASSISTANT, content = rejected),
      ChatMessage(
        role = ChatRole.USER,
        content =
          buildString {
            append(
              "The previous debrief extraction was rejected. Return only a corrected JSON result.",
            )
            append("\nProblems to fix:")
            errors.forEach { append("\n- ").append(it) }
          },
      ),
    )

  private fun validate(plan: WorkoutPlan, result: DebriefResult, forbidQuestion: Boolean): Checked {
    val errors = mutableListOf<String>()
    val sets = validateSets(plan, result.sets, errors)
    val blocks = validateBlocks(plan, result.blocks, errors)
    val runs = validateRuns(plan, result.runs, errors)
    val missing = validateMissing(plan, result.missing, errors)
    val question =
      when {
        forbidQuestion || missing.isEmpty() -> null
        result.question.isNullOrBlank() -> {
          errors += "missing fields require one short question"
          null
        }
        else -> result.question
      }
    return Checked(DebriefResult(sets, blocks, runs, missing, question), errors)
  }

  private fun validateSets(
    plan: WorkoutPlan,
    facts: List<SetFact>,
    errors: MutableList<String>,
  ): List<SetFact> = buildList {
    facts.forEach { fact ->
      val block = plan.blocks.getOrNull(fact.blockIndex)
      if (block == null) {
        errors += "set fact references unknown block ${fact.blockIndex}"
        return@forEach
      }
      val item = block.items.getOrNull(fact.itemIndex)
      if (item == null) {
        errors += "set fact references unknown item ${fact.itemIndex} in block ${fact.blockIndex}"
        return@forEach
      }
      if (fact.setIndex !in 0 until (item.sets ?: 0)) {
        errors +=
          "set fact references unknown set ${fact.setIndex} in block ${fact.blockIndex} item ${fact.itemIndex}"
        return@forEach
      }
      bounds("reps", fact.reps, 0, MAX_REPS, errors)
      bounds("kg", fact.kg, 0.0, MAX_KG, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      bounds("distanceM", fact.distanceM, 0.0, MAX_DISTANCE_M, errors)
      // A value for a field the plan does not have is not a fact; drop it silently.
      add(
        fact.copy(
          reps = fact.reps?.takeIf { item.reps != null },
          kg = fact.kg?.takeIf { item.load?.kg != null },
          timeSec = fact.timeSec?.takeIf { item.timeSec != null },
          distanceM = fact.distanceM?.takeIf { item.distanceM != null },
        ),
      )
    }
  }

  private fun validateBlocks(
    plan: WorkoutPlan,
    facts: List<BlockFact>,
    errors: MutableList<String>,
  ): List<BlockFact> = buildList {
    facts.forEach { fact ->
      val block = plan.blocks.getOrNull(fact.blockIndex)
      if (block == null) {
        errors += "block fact references unknown block ${fact.blockIndex}"
        return@forEach
      }
      if (!block.hasScore) return@forEach
      bounds("rounds", fact.rounds, 0, MAX_ROUNDS, errors)
      bounds("extraReps", fact.extraReps, 0, MAX_EXTRA_REPS, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      add(fact)
    }
  }

  private fun validateRuns(
    plan: WorkoutPlan,
    facts: List<RunFact>,
    errors: MutableList<String>,
  ): List<RunFact> = buildList {
    facts.forEach { fact ->
      val item = plan.blocks.getOrNull(fact.blockIndex)?.items?.getOrNull(fact.itemIndex)
      if (item == null) {
        errors += "run fact references unknown item ${fact.itemIndex} in block ${fact.blockIndex}"
        return@forEach
      }
      // A run fact on an item with no planned distance or time has no field to fill.
      if (item.distanceM == null && item.timeSec == null) return@forEach
      bounds("distanceM", fact.distanceM, 0.0, MAX_DISTANCE_M, errors)
      bounds("timeSec", fact.timeSec, 0, MAX_TIME_SEC, errors)
      add(fact)
    }
  }

  private fun validateMissing(
    plan: WorkoutPlan,
    refs: List<MissingField>,
    errors: MutableList<String>,
  ): List<MissingField> = buildList {
    refs.forEach { ref ->
      val block = plan.blocks.getOrNull(ref.blockIndex)
      if (block == null) {
        errors += "missing reference points to unknown block ${ref.blockIndex}"
        return@forEach
      }
      val item = ref.itemIndex?.let { block.items.getOrNull(it) }
      if (ref.itemIndex != null && item == null) {
        errors +=
          "missing reference points to unknown item ${ref.itemIndex} in block ${ref.blockIndex}"
        return@forEach
      }
      if (ref.setIndex != null && (item == null || ref.setIndex !in 0 until (item.sets ?: 0))) {
        errors += "missing reference points to unknown set ${ref.setIndex}"
        return@forEach
      }
      if (ref.field !in MISSING_FIELDS) {
        errors += "unknown missing field ${ref.field}"
        return@forEach
      }
      add(ref)
    }
  }

  private fun bounds(name: String, value: Int?, min: Int, max: Int, errors: MutableList<String>) {
    if (value != null && value !in min..max) {
      errors += "$name must be between $min and $max, got $value"
    }
  }

  private fun bounds(
    name: String,
    value: Double?,
    min: Double,
    max: Double,
    errors: MutableList<String>,
  ) {
    if (value != null && (value.isNaN() || value !in min..max)) {
      errors += "$name must be between $min and $max, got $value"
    }
  }
}
