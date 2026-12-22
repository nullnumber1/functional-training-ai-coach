package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.MAX_OUTPUT_TOKENS
import com.nullnumber1.aifit.core.ai.client.StreamUpdate
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.sanitizeWorkoutTitle
import com.nullnumber1.aifit.core.model.workoutPlanSchema
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val SCHEMA_NAME = "workout_plan"
private const val MAX_RETRIES = 2

/** Outcome of a structured workout request, including every completion attempt that was made. */
sealed interface StructuredWorkoutResult {
  data class Success(
    val plan: WorkoutPlan,
    val attempts: Int,
    val usage: Usage,
  ) : StructuredWorkoutResult

  /**
   * @param errors problems from the last rejected completion; empty when the client failed.
   * @param attempts number of completions made, including the one that failed or was rejected last.
   * @param usage tokens spent on all completions that returned usage; a client failure has none.
   */
  data class Failure(
    val errors: List<String>,
    val reason: StructuredFailureReason,
    val attempts: Int,
    val usage: Usage,
  ) : StructuredWorkoutResult
}

/** Why a structured workout request failed. */
sealed interface StructuredFailureReason {
  /** A typed [AiError] from the client; network retries belong to the client, not here. */
  data class ClientError(val error: AiError) : StructuredFailureReason

  /** Parse or validation problems remained after all repair attempts were used. */
  data object RetriesExhausted : StructuredFailureReason
}

/**
 * Asks the model for a [WorkoutPlan], parses it and validates it. A rejected answer is sent back as
 * its own [ChatRole.ASSISTANT] message, followed by a [ChatRole.USER] message with the list of
 * problems, up to [MAX_RETRIES] times. The JSON Schema is always generated from [WorkoutPlan] by
 * [workoutPlanSchema]. A caller-specific check (for example, locked blocks of a rework) runs on
 * every parsed plan next to the validator and shares the same repair budget.
 *
 * The primary request sends the schema as `response_format`. If the provider rejects it with a
 * schema-naming 400, the same messages are retried with the schema appended to the last user
 * message and no `response_format`; every repair of that answer uses the same fallback. The
 * transition costs no repair attempt: at most `1 + 1 + MAX_RETRIES` requests are made.
 * [schemaSupport] remembers the pair for the lifetime of the process, so later requests start in
 * fallback mode.
 *
 * The dialect follows the host of the configured base URL: Anthropic needs implicit nullability
 * (its limit is 16 union fields), every other provider is treated as OpenAI strict. [baseUrl]
 * defaults to an OpenAI-compatible provider for callers without settings.
 */
class StructuredWorkoutRequest(
  private val client: ChatClient,
  private val validator: WorkoutValidator,
  private val baseUrl: String = "",
  private val model: String = "",
  private val schemaSupport: SchemaSupportCache = SchemaSupportCache.processWide,
) {
  private val schema = workoutPlanSchema(schemaDialectFor(baseUrl))
  // A field may be absent or explicitly null; both decode as null for every nullable property.
  private val json = Json {
    ignoreUnknownKeys = false
    explicitNulls = false
  }

  suspend operator fun invoke(
    messages: List<ChatMessage>,
    targetMinutes: Int?,
    check: (WorkoutPlan) -> List<String> = { emptyList() },
    lockedBlocks: Set<Int> = emptySet(),
    onProgress: suspend (WorkoutStreamProgress) -> Unit = {},
  ): StructuredWorkoutResult {
    var withResponseFormat = !schemaSupport.isUnsupported(baseUrl, model)
    var requestMessages = if (withResponseFormat) messages else messages.withSchemaInPrompt(schema)
    var maxAttempts = MAX_RETRIES + 1
    var lastErrors = emptyList<String>()
    var promptTokens = 0
    var completionTokens = 0
    var attempt = 0
    var repairing = false
    var result: StructuredWorkoutResult? = null
    val counter = PartialWorkoutBlocksCounter()

    while (result == null && attempt < maxAttempts) {
      attempt++
      counter.reset()
      val answer = ask(requestMessages, withResponseFormat, repairing, counter, onProgress)
      when (answer) {
        is AiResult.Failure ->
          if (withResponseFormat && isSchemaUnsupported(answer.error)) {
            schemaSupport.markUnsupported(baseUrl, model)
            withResponseFormat = false
            maxAttempts++
            requestMessages = requestMessages.withSchemaInPrompt(schema)
          } else {
            result = clientFailure(answer.error, attempt, promptTokens, completionTokens)
          }
        is AiResult.Success -> {
          // A stream that ended before its usage chunk still carries a usable answer; its tokens
          // are simply unknown and contribute nothing to the request total.
          promptTokens += answer.value.usage?.promptTokens ?: 0
          completionTokens += answer.value.usage?.completionTokens ?: 0
          onProgress(
            WorkoutStreamProgress(
              stage = WorkoutStreamStage.Validating,
              receivedChars = answer.value.content.length,
              completedBlocks = counter.completedBlocks,
            ),
          )
          val outcome =
            evaluate(answer.value.content, withResponseFormat, targetMinutes, lockedBlocks, check)
          if (outcome.plan != null && outcome.errors.isEmpty()) {
            result =
              StructuredWorkoutResult.Success(
                plan = outcome.plan,
                attempts = attempt,
                usage = Usage(promptTokens, completionTokens),
              )
          } else {
            lastErrors = outcome.errors
            requestMessages = requestMessages + repairMessages(answer.value.content, lastErrors)
            repairing = true
          }
        }
      }
    }
    return result
      ?: StructuredWorkoutResult.Failure(
        errors = lastErrors,
        reason = StructuredFailureReason.RetriesExhausted,
        attempts = attempt,
        usage = Usage(promptTokens, completionTokens),
      )
  }

  private suspend fun ask(
    messages: List<ChatMessage>,
    withResponseFormat: Boolean,
    repairing: Boolean,
    counter: PartialWorkoutBlocksCounter,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
  ): AiResult<ChatCompletion> {
    val baseStage = if (repairing) WorkoutStreamStage.Repairing else WorkoutStreamStage.Connecting
    val deltaStage = if (repairing) WorkoutStreamStage.Repairing else WorkoutStreamStage.Receiving
    onProgress(WorkoutStreamProgress(stage = baseStage))
    val onUpdate: suspend (StreamUpdate) -> Unit = { update ->
      when (update) {
        StreamUpdate.Reset -> {
          counter.reset()
          onProgress(
            WorkoutStreamProgress(
              stage = baseStage,
              receivedChars = 0,
              completedBlocks = 0,
            ),
          )
        }
        is StreamUpdate.Delta -> {
          val blocks = counter.feed(update.text)
          onProgress(
            WorkoutStreamProgress(
              stage = deltaStage,
              receivedChars = update.totalChars,
              completedBlocks = blocks,
            ),
          )
        }
      }
    }
    return if (withResponseFormat) {
      client.completeStream(messages, schema, SCHEMA_NAME, MAX_OUTPUT_TOKENS, onUpdate)
    } else {
      client.completeTextStream(messages, MAX_OUTPUT_TOKENS, onUpdate)
    }
  }

  private fun evaluate(
    content: String,
    withResponseFormat: Boolean,
    targetMinutes: Int?,
    lockedBlocks: Set<Int>,
    check: (WorkoutPlan) -> List<String>,
  ): ParsedPlan {
    val parsed = parse(content, withResponseFormat)
    val errors =
      if (parsed.plan == null) parsed.errors
      else validator.validate(parsed.plan, targetMinutes, lockedBlocks) + check(parsed.plan)
    return ParsedPlan(parsed.plan, errors)
  }

  private fun clientFailure(
    error: AiError,
    attempt: Int,
    promptTokens: Int,
    completionTokens: Int,
  ) =
    StructuredWorkoutResult.Failure(
      errors = emptyList(),
      reason = StructuredFailureReason.ClientError(error),
      attempts = attempt,
      usage = Usage(promptTokens, completionTokens),
    )

  private fun parse(content: String, withResponseFormat: Boolean): ParsedPlan =
    try {
      val text = if (withResponseFormat) content else extractJsonObject(content)
      val plan = json.decodeFromString<WorkoutPlan>(text)
      // Scrub before validation: a title with a check-in value must never reach a repair prompt or
      // be stored, and the validator still rejects a title that becomes blank after the scrub.
      ParsedPlan(plan.copy(title = sanitizeWorkoutTitle(plan.title)), emptyList())
    } catch (e: SerializationException) {
      ParsedPlan(
        null,
        listOf(client.errorDetail("invalid workout JSON: ${e.message ?: "unknown parsing error"}")),
      )
    }

  private fun repairMessages(rejected: String, errors: List<String>) =
    listOf(
      ChatMessage(role = ChatRole.ASSISTANT, content = rejected),
      ChatMessage(
        role = ChatRole.USER,
        content =
          buildString {
            append("The previous workout plan was rejected. Return only a corrected JSON plan.")
            append("\nProblems to fix:")
            errors.forEach { append("\n- ").append(it) }
          },
      ),
    )

  private data class ParsedPlan(val plan: WorkoutPlan?, val errors: List<String>)
}

/**
 * Takes the JSON object out of a plain-text answer: an optional Markdown fence, any preamble and
 * any trailing text are dropped so the strict decoder sees the same JSON as on the primary path.
 * Braces inside JSON strings do not end the object. Unbalanced input is returned unchanged, which
 * produces the usual parse error with its detail scrubbed by the client.
 */
internal fun extractJsonObject(content: String): String {
  val text = content.trim()
  val body =
    if (text.startsWith("```")) {
      text.substringAfter('\n').substringBeforeLast("```").trim()
    } else {
      text
    }
  return firstJsonObject(body)
}

/** Cuts at the brace that closes the first object, ignoring braces inside its JSON strings. */
private fun firstJsonObject(body: String): String {
  val start = body.indexOf('{')
  if (start < 0) return body
  var depth = 0
  var inString = false
  var escaped = false
  var end = body.length
  var index = start
  while (index < body.length && end == body.length) {
    val char = body[index]
    if (inString) {
      when {
        escaped -> escaped = false
        char == '\\' -> escaped = true
        char == '"' -> inString = false
      }
    } else {
      when (char) {
        '"' -> inString = true
        '{' -> depth++
        '}' -> {
          depth--
          if (depth == 0) end = index + 1
        }
      }
    }
    index++
  }
  return body.substring(start, end)
}
