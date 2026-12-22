package com.nullnumber1.aifit.core.ai.client

import java.io.Closeable
import kotlinx.serialization.json.JsonObject

/**
 * Output token limit shared by every completion. The provider counts the model's reasoning and the
 * final answer against the same limit, so the budget must leave room for both.
 */
internal const val MAX_OUTPUT_TOKENS = 8192

/** Result-like type of the AI layer: a call either succeeds or fails with a typed [AiError]. */
sealed interface AiResult<out T> {
  data class Success<out T>(val value: T) : AiResult<T>

  data class Failure(val error: AiError) : AiResult<Nothing>
}

/**
 * Provider-independent chat completions port. No exceptions escape its methods. The owner of an
 * instance closes it through [Closeable.close] when the scope ends.
 */
interface ChatClient : Closeable {
  suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion>

  /**
   * Sends [messages] with no `response_format` field: the fallback for providers that reject JSON
   * Schema (§5.2). The default is only a compatibility bridge for test doubles that do not model
   * the wire; it delegates to [complete] and therefore still sends a schema. An implementation that
   * talks to a provider must override it and omit the field, keeping the same key, headers,
   * endpoint and retries.
   */
  suspend fun completeText(messages: List<ChatMessage>, maxTokens: Int): AiResult<ChatCompletion> =
    complete(messages, JsonObject(emptyMap()), "text", maxTokens)

  /**
   * Streams a completion and reports each content delta through [onUpdate]. The default delegates
   * to [complete] so test doubles that do not model the wire keep working.
   */
  suspend fun completeStream(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit = {},
  ): AiResult<ChatCompletion> = complete(messages, schema, schemaName, maxTokens)

  /** Streamed counterpart of [completeText]; the default delegates to the non-streaming call. */
  suspend fun completeTextStream(
    messages: List<ChatMessage>,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit = {},
  ): AiResult<ChatCompletion> = completeText(messages, maxTokens)

  /**
   * Makes provider diagnostics safe to expose in [AiError]. The default truncates only; a client
   * that holds an API key overrides it to scrub the exact key, so callers never need their own copy
   * of the key and cannot go stale when settings change.
   */
  fun errorDetail(text: String): String = scrubAndTruncate(text, "")
}
