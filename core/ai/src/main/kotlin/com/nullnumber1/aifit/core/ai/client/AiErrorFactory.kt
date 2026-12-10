package com.nullnumber1.aifit.core.ai.client

private const val MAX_ERROR_TEXT_LENGTH = 500

/**
 * Scrubs [secret] from error text and truncates it. Every key-aware client supplies its configured
 * API key, so no shape heuristics are needed: provider diagnostics such as model names and dates
 * survive unchanged, and any occurrence of the key is masked regardless of how it is quoted.
 */
internal fun scrubAndTruncate(text: String, secret: String): String {
  val masked = if (secret.isBlank()) text else text.replace(secret, MASKED_API_KEY)
  return masked.take(MAX_ERROR_TEXT_LENGTH)
}

/** Builds an [AiError.InvalidResponse] whose detail is scrubbed by the client that saw it. */
internal fun invalidResponse(detail: String, client: ChatClient): AiError.InvalidResponse =
  AiError.InvalidResponse(client.errorDetail(detail))
