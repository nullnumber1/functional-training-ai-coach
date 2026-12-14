package com.nullnumber1.aifit.core.ai.client

/**
 * Typed failure of a chat completion call. Text fields are scrubbed of the API key and truncated,
 * so any error can be shown or reported without leaking credentials.
 */
sealed interface AiError {
  /**
   * [retryable] is false for a stream that stalled after the response started: retrying a provider
   * that sends no bytes only makes the caller wait longer.
   */
  data class Network(val detail: String, val retryable: Boolean = true) : AiError

  data object Timeout : AiError

  data class Http(val status: Int, val body: String) : AiError

  data class RateLimited(val retryAfterSeconds: Long?) : AiError

  data class InvalidResponse(val detail: String) : AiError

  data object Refused : AiError

  data object Truncated : AiError
}
