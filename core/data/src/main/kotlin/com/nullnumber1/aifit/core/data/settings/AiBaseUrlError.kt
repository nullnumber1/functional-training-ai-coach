package com.nullnumber1.aifit.core.data.settings

import java.net.URI

/** Why an AI base URL cannot be saved. Shared by settings, onboarding and the repository. */
enum class AiBaseUrlError {
  Empty,
  NotHttps,
  Malformed,
}

/**
 * Pure check for an AI base URL, independent of the surface that collected it. Blank input is
 * [AiBaseUrlError.Empty]; a non-https scheme is [AiBaseUrlError.NotHttps]; an unparsable URI or one
 * without a host is [AiBaseUrlError.Malformed]. The scheme is compared case-insensitively so that
 * every caller accepts the same input.
 */
fun validateAiBaseUrl(value: String): AiBaseUrlError? {
  val trimmed = value.trim()
  if (trimmed.isEmpty()) return AiBaseUrlError.Empty
  val uri = runCatching { URI(trimmed) }.getOrNull()
  val scheme = uri?.scheme
  return when {
    uri == null || scheme == null -> AiBaseUrlError.Malformed
    !scheme.equals("https", ignoreCase = true) -> AiBaseUrlError.NotHttps
    uri.host.isNullOrEmpty() -> AiBaseUrlError.Malformed
    else -> null
  }
}

/** Message for a rejected [AiBaseUrlError], used by repository guards. */
fun AiBaseUrlError.message(): String =
  when (this) {
    AiBaseUrlError.Empty -> "Base URL must not be blank."
    AiBaseUrlError.NotHttps -> "Base URL must use https."
    AiBaseUrlError.Malformed -> "Base URL must be an absolute https URL with a host."
  }

/**
 * Trims the input and lowercases the scheme of an accepted URL. Only the scheme changes: the host,
 * path and query are kept exactly as entered. Call after [validateAiBaseUrl] has accepted the
 * value.
 */
fun normalizeAiBaseUrl(value: String): String {
  val trimmed = value.trim()
  val scheme = runCatching { URI(trimmed).scheme }.getOrNull() ?: return trimmed
  return scheme.lowercase() + trimmed.substring(scheme.length)
}
