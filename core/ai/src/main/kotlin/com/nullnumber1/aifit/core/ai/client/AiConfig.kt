package com.nullnumber1.aifit.core.ai.client

/** Connection settings for an OpenAI-compatible chat completions provider. */
data class AiConfig(
  val baseUrl: String,
  val model: String,
  val apiKey: String,
) {
  // The key stays out of logs and error reports: never include it in the generated representation.
  override fun toString(): String =
    "AiConfig(baseUrl=$baseUrl, model=$model, apiKey=$MASKED_API_KEY)"
}

internal const val MASKED_API_KEY: String = "***"
