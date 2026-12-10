package com.nullnumber1.aifit.features.settings.sheet

import java.net.URI

internal const val MIN_TOKEN_BUDGET = 2_000
internal const val MAX_TOKEN_BUDGET = 200_000
internal const val TOKEN_BUDGET_STEP = 1_000

/** Why a base URL cannot be saved. */
internal enum class BaseUrlError {
  Empty,
  NotHttps,
  Malformed,
}

/**
 * Pure check for an AI base URL. Blank input is [BaseUrlError.Empty]; an explicit non-https scheme
 * is [BaseUrlError.NotHttps]; an unparsable URI or one without a host is [BaseUrlError.Malformed].
 */
internal fun validateBaseUrl(value: String): BaseUrlError? {
  val trimmed = value.trim()
  if (trimmed.isEmpty()) return BaseUrlError.Empty
  val uri = runCatching { URI(trimmed) }.getOrNull()
  val scheme = uri?.scheme
  return when {
    uri == null || scheme == null -> BaseUrlError.Malformed
    !scheme.equals("https", ignoreCase = true) -> BaseUrlError.NotHttps
    uri.host.isNullOrEmpty() -> BaseUrlError.Malformed
    else -> null
  }
}

/** Moves a token budget by whole [TOKEN_BUDGET_STEP]s and keeps it inside the accepted range. */
internal fun stepBudget(value: Int, delta: Int): Int =
  (value.toLong() + delta.toLong() * TOKEN_BUDGET_STEP)
    .coerceIn(MIN_TOKEN_BUDGET.toLong(), MAX_TOKEN_BUDGET.toLong())
    .toInt()
