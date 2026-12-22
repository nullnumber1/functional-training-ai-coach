package com.nullnumber1.aifit.core.ai.debrief.acceptance

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.lang.reflect.Proxy
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal val runTotalSettings =
  FakeSettings(
    AiSettings("https://example.test/v1/", "synthetic-model", 20_000, true),
    "synthetic-key",
  )

internal val completedAt: Instant = Instant.fromEpochMilliseconds(1_796_000_000_000L)

/** One block per item, in the given order. */
internal fun planOf(vararg items: Item): WorkoutPlan =
  WorkoutPlan(
    title = "Synthetic session",
    rationale = "",
    estimatedMinutes = 60,
    blocks =
      items.map { item ->
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.ForTime,
          timer = TimerSpec(null, null, null, null, null, null),
          items = listOf(item),
          note = null,
        )
      },
  )

internal fun plannedItem(
  id: String,
  sets: Int?,
  reps: Int? = null,
  timeSec: Int? = null,
  distanceM: Int? = null,
) =
  Item(
    exerciseId = id,
    newExercise = null,
    sets = sets,
    reps = reps,
    timeSec = timeSec,
    distanceM = distanceM,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

internal fun completedRecord(plan: WorkoutPlan, logs: List<SetLog>, pending: Boolean) =
  WorkoutRecord(
    id = "synthetic-run",
    createdAt = completedAt,
    status = WorkoutStatus.Completed,
    checkin = null,
    plan = plan,
    promptVersion = 1,
    edits = emptyList(),
    setLogs = logs,
    metconResults = emptyList(),
    feedback = Feedback(7, "Synthetic note.", emptyMap()),
    completedAt = completedAt,
    debriefPending = pending,
  )

/** Synthetic provider: one answer per request, null is a dropped connection. */
internal class RunTotalProvider(private vararg val answers: DebriefResult?) : ChatClient {
  val requests = mutableListOf<List<ChatMessage>>()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    val answer = answers.getOrNull(requests.size)
    requests += messages
    return if (answer == null) AiResult.Failure(AiError.Timeout)
    else AiResult.Success(ChatCompletion(Json.encodeToString(answer), null, "stop"))
  }

  override fun close() = Unit
}

private val noWorkouts: WorkoutRepository =
  Proxy.newProxyInstance(
    WorkoutRepository::class.java.classLoader,
    arrayOf(WorkoutRepository::class.java),
  ) { _, method, _ ->
    error("${method.name} is not used by a pending debrief")
  } as WorkoutRepository

/** One completed workout whose debrief stays pending until its facts are stored. */
internal class PendingRunTotal(plan: WorkoutPlan) : WorkoutRepository by noWorkouts {
  val stored = mutableListOf<DebriefFacts>()
  private val record = completedRecord(plan, emptyList(), pending = true)

  override suspend fun pendingDebrief(): List<WorkoutRecord> =
    if (stored.isEmpty()) listOf(record) else emptyList()

  override suspend fun savePendingDebriefFacts(id: String, facts: DebriefFacts) {
    stored += facts
  }
}
