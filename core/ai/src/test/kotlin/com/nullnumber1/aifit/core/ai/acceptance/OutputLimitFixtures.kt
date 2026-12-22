package com.nullnumber1.aifit.core.ai.acceptance

import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.usecase.ai
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.time.Instant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal const val PRIMARY_BASE_URL = "https://provider.example/v1/"
internal const val FALLBACK_BASE_URL = "https://fallback.example/v1/"
internal const val FALLBACK_MODEL = "fallback-model"

/**
 * Settings with a provider pair no other test uses: the schema support cache is process-wide, so a
 * shared pair could start a request in fallback mode depending on test order.
 */
internal val limitAi =
  ai.copy(baseUrl = "https://output-limit.invalid/v1", model = "output-limit-model")

internal val requestMessages =
  listOf(
    ChatMessage(ChatRole.SYSTEM, "system prompt"),
    ChatMessage(ChatRole.USER, "user prompt"),
  )

/** One call the production code made on the [ChatClient] port. */
internal data class SentRequest(
  val messages: List<ChatMessage>,
  val schema: JsonObject,
  val schemaName: String,
  val maxTokens: Int,
  val withResponseFormat: Boolean,
)

/**
 * Records every request and answers from a queue. The default stream methods of [ChatClient] route
 * to [complete] and [completeText], so streaming callers are recorded like their wire body.
 */
internal class RecordingChatClient(vararg answers: AiResult<ChatCompletion>) : ChatClient {
  private val queued = answers.toMutableList()
  val sent = mutableListOf<SentRequest>()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    sent += SentRequest(messages, schema, schemaName, maxTokens, withResponseFormat = true)
    return queued.removeFirst()
  }

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    sent +=
      SentRequest(
        messages,
        JsonObject(emptyMap()),
        "text",
        maxTokens,
        withResponseFormat = false,
      )
    return queued.removeFirst()
  }

  override fun errorDetail(text: String): String = text

  override fun close() = Unit
}

internal fun answer(content: String): AiResult<ChatCompletion> =
  AiResult.Success(ChatCompletion(content, Usage(1, 1), "stop"))

internal fun sessionPlan(title: String = "Synthetic session", minutes: Int = 40): WorkoutPlan =
  WorkoutPlan(
    title = title,
    rationale = "Synthetic rationale.",
    estimatedMinutes = minutes,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items =
            listOf(
              Item(
                exerciseId = "squat",
                newExercise = null,
                sets = 3,
                reps = 8,
                timeSec = null,
                distanceM = null,
                calories = null,
                load = Load(kg = 40.0, rpe = null, percent1rm = null),
                restSec = 90,
                note = null,
              ),
            ),
          note = null,
        ),
      ),
  )

internal fun sessionPlanJson(plan: WorkoutPlan = sessionPlan()): String = Json.encodeToString(plan)

internal val sessionValidator =
  WorkoutValidator(catalog = mapOf("squat" to emptyList()), availableEquipment = emptySet())

/** One completed workout, newest first when a caller builds a history out of an index range. */
internal fun completedWorkout(index: Int): WorkoutRecord {
  val at = Instant.fromEpochMilliseconds(1_794_000_000_000L + index * 86_400_000L)
  return WorkoutRecord(
    id = "w$index",
    createdAt = at,
    status = WorkoutStatus.Completed,
    checkin = null,
    plan = sessionPlan("Workout $index"),
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    feedback = Feedback(6, "Synthetic feedback.", emptyMap()),
    completedAt = at,
  )
}
