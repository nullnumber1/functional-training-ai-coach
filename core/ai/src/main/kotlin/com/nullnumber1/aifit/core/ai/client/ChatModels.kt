package com.nullnumber1.aifit.core.ai.client

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
enum class ChatRole {
  @SerialName("system") SYSTEM,
  @SerialName("user") USER,
  @SerialName("assistant") ASSISTANT,
}

@Serializable data class ChatMessage(val role: ChatRole, val content: String)

@Serializable
data class ChatCompletionRequest(
  val model: String,
  val messages: List<ChatMessage>,
  /** Null on the fallback path: the key must be absent from the wire body, not null. */
  @SerialName("response_format") val responseFormat: ResponseFormat? = null,
  @SerialName("max_tokens") val maxTokens: Int,
  val stream: Boolean? = null,
  @SerialName("stream_options") val streamOptions: StreamOptions? = null,
)

@Serializable
data class ResponseFormat(
  val type: String = "json_schema",
  @SerialName("json_schema") val jsonSchema: JsonSchemaSpec,
)

@Serializable
data class JsonSchemaSpec(
  val name: String,
  val strict: Boolean = true,
  val schema: JsonObject,
)

@Serializable
data class ChatCompletionResponse(
  val choices: List<Choice> = emptyList(),
  val usage: Usage? = null,
)

@Serializable
data class Choice(
  val message: ResponseMessage,
  @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class ResponseMessage(
  val content: String? = null,
  val refusal: String? = null,
)

@Serializable
data class Usage(
  @SerialName("prompt_tokens") val promptTokens: Int,
  @SerialName("completion_tokens") val completionTokens: Int,
)

/** Asks the provider to emit usage in the final chunk of a streamed completion. */
@Serializable
data class StreamOptions(@SerialName("include_usage") val includeUsage: Boolean = true)

/** One SSE frame of an OpenAI-compatible streamed completion. */
@Serializable
data class ChatCompletionChunk(
  val choices: List<ChunkChoice> = emptyList(),
  val usage: Usage? = null,
  val error: StreamErrorDetail? = null,
)

@Serializable
data class ChunkChoice(
  val delta: ChunkDelta = ChunkDelta(),
  @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable data class ChunkDelta(val content: String? = null, val refusal: String? = null)

@Serializable
data class StreamErrorDetail(
  val message: String? = null,
  val type: String? = null,
  val code: String? = null,
)

/** Progress of a streamed call. [Reset] discards deltas collected by a failed attempt. */
sealed interface StreamUpdate {
  /** Emitted before a retry after a failed stream attempt so downstream buffers reset. */
  data object Reset : StreamUpdate

  /** One non-empty content delta and the cumulative character count for the current attempt. */
  data class Delta(val text: String, val totalChars: Int) : StreamUpdate
}

/**
 * Parsed completion returned to callers. Usage is null when a stream ends before its usage chunk.
 */
data class ChatCompletion(
  val content: String,
  val usage: Usage?,
  val finishReason: String,
)
