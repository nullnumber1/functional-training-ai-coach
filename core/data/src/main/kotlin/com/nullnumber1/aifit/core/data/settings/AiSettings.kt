package com.nullnumber1.aifit.core.data.settings

/** AI connection settings; [hasKey] is read from [AiKeyStore], never from DataStore. */
data class AiSettings(
  val baseUrl: String,
  val model: String,
  val tokenBudget: Int,
  val hasKey: Boolean,
)
