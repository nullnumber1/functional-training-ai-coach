package com.nullnumber1.aifit.core.ai.client

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val DATA_PREFIX = "data:"
private const val DONE_MARKER = "[DONE]"
private const val HTTP_SERVICE_UNAVAILABLE = 503
private const val MILLIS_PER_SECOND = 1_000L

/**
 * A stream that has started must keep producing data or keep-alive events. Non-streaming answers
 * legitimately send nothing until they are ready, so the shared 180 s socket limit stays in place;
 * only the body of a started stream gets this shorter idle bound.
 */
internal const val SSE_IDLE_TIMEOUT_MS: Long = 45_000L

/** Same wire rules as the non-streaming client: unknown chunk fields are tolerated. */
private val sseJson = Json { ignoreUnknownKeys = true }

private class SseState {
  val content = StringBuilder()
  var usage: Usage? = null
  var finishReason: String? = null
}

private class SseLineRead(val line: String?, val failure: AiResult.Failure?)

/**
 * One SSE line, or a network failure if no line arrives within the idle limit. Each successful read
 * restarts the limit, so keep-alive comments count as events.
 */
private suspend fun readLine(
  channel: ByteReadChannel,
  idleTimeoutMillis: Long,
  errorDetail: (String) -> String,
): SseLineRead =
  try {
    withTimeout(idleTimeoutMillis) {
      // The replacement byte API has no line reader; SSE frames are line-delimited.
      @Suppress("DEPRECATION") SseLineRead(channel.readUTF8Line(), null)
    }
  } catch (_: TimeoutCancellationException) {
    SseLineRead(
      null,
      AiResult.Failure(
        AiError.Network(
          errorDetail("no stream event for ${idleTimeoutMillis / MILLIS_PER_SECOND} s"),
          retryable = false,
        ),
      ),
    )
  }

/** Reads an OpenAI-compatible event stream to EOF or `data: [DONE]`, reporting content deltas. */
internal suspend fun readSseCompletion(
  channel: ByteReadChannel,
  errorDetail: (String) -> String,
  onUpdate: suspend (StreamUpdate) -> Unit,
  idleTimeoutMillis: Long = SSE_IDLE_TIMEOUT_MS,
): AiResult<ChatCompletion> {
  val state = SseState()
  var data = StringBuilder()
  var eventName: String? = null
  var sawDone = false
  var earlyFailure: AiResult.Failure? = null
  while (earlyFailure == null) {
    val read = readLine(channel, idleTimeoutMillis, errorDetail)
    if (read.failure == null) {
      // SSE needs a nullable line read to tell EOF from an empty keep-alive line.
      val line = read.line
      val payload =
        line?.takeIf { it.startsWith(DATA_PREFIX) }?.removePrefix(DATA_PREFIX)?.removePrefix(" ")
      if (line == null || payload == DONE_MARKER) {
        sawDone = payload == DONE_MARKER
        break
      }
      when {
        line.isEmpty() -> {
          val failure = dispatch(data.toString(), eventName, state, errorDetail, onUpdate)
          data = StringBuilder()
          eventName = null
          if (failure != null) earlyFailure = failure
        }
        line.startsWith(":") -> Unit
        line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
        payload != null -> {
          if (data.isNotEmpty()) data.append('\n')
          data.append(payload)
        }
      }
    } else {
      earlyFailure = read.failure
    }
  }
  if (earlyFailure != null) return earlyFailure
  val failure = dispatch(data.toString(), eventName, state, errorDetail, onUpdate)
  return failure ?: finish(state, sawDone, errorDetail)
}

private suspend fun dispatch(
  data: String,
  eventName: String?,
  state: SseState,
  errorDetail: (String) -> String,
  onUpdate: suspend (StreamUpdate) -> Unit,
): AiResult.Failure? =
  if (data.isBlank()) {
    null
  } else {
    try {
      val chunk = sseJson.decodeFromString<ChatCompletionChunk>(data)
      if (eventName == "error" || chunk.error != null) {
        streamError(chunk.error, data, errorDetail)
      } else {
        applyChunk(chunk, state, onUpdate)
      }
    } catch (e: SerializationException) {
      AiResult.Failure(AiError.InvalidResponse(errorDetail(e.message.orEmpty())))
    }
  }

private suspend fun applyChunk(
  chunk: ChatCompletionChunk,
  state: SseState,
  onUpdate: suspend (StreamUpdate) -> Unit,
): AiResult.Failure? {
  chunk.usage?.let { state.usage = it }
  val choice = chunk.choices.firstOrNull()
  return when {
    choice == null -> null
    !choice.delta.refusal.isNullOrBlank() -> AiResult.Failure(AiError.Refused)
    else -> {
      val delta = choice.delta.content
      if (!delta.isNullOrEmpty()) {
        state.content.append(delta)
        onUpdate(StreamUpdate.Delta(delta, state.content.length))
      }
      choice.finishReason?.let { state.finishReason = it }
      null
    }
  }
}

private fun streamError(
  error: StreamErrorDetail?,
  data: String,
  errorDetail: (String) -> String,
): AiResult.Failure {
  // An error event without a structured error body carries only its raw data.
  val detail = errorDetail(error?.message ?: data.trim())
  return AiResult.Failure(
    when (error?.type) {
      "rate_limit_error" -> AiError.RateLimited(retryAfterSeconds = null)
      "overloaded_error",
      "server_error" -> AiError.Http(HTTP_SERVICE_UNAVAILABLE, detail)
      else -> AiError.InvalidResponse(detail)
    },
  )
}

private fun finish(
  state: SseState,
  sawDone: Boolean,
  errorDetail: (String) -> String,
): AiResult<ChatCompletion> {
  val reason = state.finishReason
  val content = state.content.toString()
  val usage = state.usage
  fun invalid(detail: String) = AiResult.Failure(AiError.InvalidResponse(errorDetail(detail)))
  return when {
    reason == null && !sawDone ->
      AiResult.Failure(AiError.Network(errorDetail("stream ended before completion")))
    reason == null -> invalid("missing finish_reason")
    reason == "length" -> AiResult.Failure(AiError.Truncated)
    reason == "content_filter" || reason == "refusal" -> AiResult.Failure(AiError.Refused)
    reason != "stop" -> invalid("unknown finish_reason: $reason")
    content.isBlank() -> invalid("empty message content")
    // A provider may disconnect after the final content chunk but before the usage chunk. The
    // answer is already complete, so keep it and leave usage unknown instead of failing it.
    usage == null -> AiResult.Success(ChatCompletion(content, null, reason))
    else -> AiResult.Success(ChatCompletion(content, usage, reason))
  }
}
