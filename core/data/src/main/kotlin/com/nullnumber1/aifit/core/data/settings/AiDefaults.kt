package com.nullnumber1.aifit.core.data.settings

/**
 * Starting values from R1. The default model is the owner's 07.12 decision based on R2; the token
 * budget is calibrated after the R2 usage measurement.
 */
object AiDefaults {
  const val BASE_URL: String = "https://api.anthropic.com/v1/"
  const val MODEL: String = "claude-sonnet-5-5"
  const val TOKEN_BUDGET: Int = 16_000
}
