package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.model.SchemaDialect

private const val ANTHROPIC_HOST = "api.anthropic.com"

/** Picks the response schema dialect from the host of the configured base URL. */
internal fun schemaDialectFor(baseUrl: String): SchemaDialect {
  val host = baseUrl.substringAfter("://", "").substringBefore('/').substringBefore(':').lowercase()
  return if (host == ANTHROPIC_HOST) SchemaDialect.Anthropic else SchemaDialect.OpenAiStrict
}
