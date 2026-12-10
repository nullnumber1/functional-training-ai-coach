package com.nullnumber1.aifit.core.ai.client

/**
 * Typed failure of a chat completion call. Text fields are scrubbed of the API key and truncated,
 * so any error can be shown or reported without leaking credentials.
 */
sealed interface AiError {
  data class Network(val detail: String) : AiError

  data object Timeout : AiError

  data class Http(val status: Int, val body: String) : AiError

  data class RateLimited(val retryAfterSeconds: Long?) : AiError

  data class InvalidResponse(val detail: String) : AiError

  data object Refused : AiError

  data object Truncated : AiError
}
