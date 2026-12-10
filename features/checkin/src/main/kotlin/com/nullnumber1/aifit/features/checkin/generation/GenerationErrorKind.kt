package com.nullnumber1.aifit.features.checkin.generation

import com.nullnumber1.aifit.features.checkin.R

/** Why workout generation failed; each kind maps to an actionable message on the UI. */
enum class GenerationErrorKind {
  NotConfigured,
  Offline,
  Timeout,
  Unauthorized,
  RateLimited,
  Rejected,
  Server,
  InvalidAnswer,
  CatalogUnavailable,
}

/** One source of the failure copy for the full error state and the in-place banner. */
internal fun GenerationErrorKind.bodyRes(): Int =
  when (this) {
    GenerationErrorKind.NotConfigured -> R.string.today_error_not_configured
    GenerationErrorKind.Offline -> R.string.today_error_offline
    GenerationErrorKind.Timeout -> R.string.today_error_timeout
    GenerationErrorKind.Unauthorized -> R.string.today_error_unauthorized
    GenerationErrorKind.RateLimited -> R.string.today_error_rate_limited
    GenerationErrorKind.Rejected -> R.string.today_error_rejected
    GenerationErrorKind.Server -> R.string.today_error_server
    GenerationErrorKind.InvalidAnswer -> R.string.today_error_invalid_answer
    GenerationErrorKind.CatalogUnavailable -> R.string.today_error_catalog_unavailable
  }

/** Provider, key and catalog problems are fixed in Settings; every other failure can be retried. */
internal val GenerationErrorKind.needsSettings: Boolean
  get() =
    this == GenerationErrorKind.NotConfigured ||
      this == GenerationErrorKind.Unauthorized ||
      this == GenerationErrorKind.CatalogUnavailable
