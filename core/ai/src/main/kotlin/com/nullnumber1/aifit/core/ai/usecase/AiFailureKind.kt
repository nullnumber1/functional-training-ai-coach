package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.structured.StructuredFailureReason

/** Coarse failure classes the UI can react to without exposing provider details. */
enum class AiFailureKind {
  NotConfigured,
  Offline,
  Timeout,
  Unauthorized,
  RateLimited,
  Rejected,
  Server,
  InvalidAnswer,
  /** Local refusal before any request: no exercise is available for a valid plan. */
  CatalogUnavailable,
}

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_SERVER_ERROR_FIRST = 500
private const val HTTP_SERVER_ERROR_LAST = 599

/** Maps a typed client error to a user-facing failure class. */
fun AiError.failureKind(): AiFailureKind =
  when (this) {
    is AiError.Network -> AiFailureKind.Offline
    AiError.Timeout -> AiFailureKind.Timeout
    is AiError.Http ->
      when (status) {
        HTTP_UNAUTHORIZED,
        HTTP_FORBIDDEN -> AiFailureKind.Unauthorized
        in HTTP_SERVER_ERROR_FIRST..HTTP_SERVER_ERROR_LAST -> AiFailureKind.Server
        else -> AiFailureKind.Rejected
      }
    is AiError.RateLimited -> AiFailureKind.RateLimited
    is AiError.InvalidResponse,
    AiError.Refused,
    AiError.Truncated -> AiFailureKind.InvalidAnswer
  }

/** Maps a structured request failure to the same failure classes. */
fun StructuredFailureReason.failureKind(): AiFailureKind =
  when (this) {
    is StructuredFailureReason.ClientError -> error.failureKind()
    StructuredFailureReason.RetriesExhausted -> AiFailureKind.InvalidAnswer
  }
