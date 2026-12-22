package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.MAX_OUTPUT_TOKENS
import com.nullnumber1.aifit.core.ai.client.invalidResponse
import com.nullnumber1.aifit.core.ai.structured.extractJsonObject
import com.nullnumber1.aifit.core.ai.structured.isSchemaUnsupported
import com.nullnumber1.aifit.core.ai.structured.withSchemaInPrompt
import com.nullnumber1.aifit.core.model.JsonSchema
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val SYSTEM_PROMPT = """Reply with {"ok": true}."""
private const val USER_PROMPT = "ping"
private const val SCHEMA_NAME = "ping"

/** Minimal response expected from the provider by the connection check. */
@Serializable internal data class PingAnswer(val ok: Boolean)

/** Outcome of a provider connection check. */
sealed interface ConnectionResult {
  data object Ok : ConnectionResult

  data class Failed(val error: AiError) : ConnectionResult
}

/** Checks whether the configured provider answers a minimal structured request. */
fun interface ConnectionChecker {
  suspend fun check(client: ChatClient): ConnectionResult
}

/** Sends the smallest schema-bound request that proves the provider is reachable and responsive. */
class CheckConnection : ConnectionChecker {
  private val schema = JsonSchema.of(PingAnswer.serializer())
  private val json = Json { ignoreUnknownKeys = false }

  override suspend fun check(client: ChatClient): ConnectionResult {
    val messages =
      listOf(
        ChatMessage(ChatRole.SYSTEM, SYSTEM_PROMPT),
        ChatMessage(ChatRole.USER, USER_PROMPT),
      )
    var withResponseFormat = true
    var answer = client.complete(messages, schema, SCHEMA_NAME, MAX_OUTPUT_TOKENS)
    if (answer is AiResult.Failure && isSchemaUnsupported(answer.error)) {
      // A connection check never consults or changes the process-wide schema support record.
      answer = client.completeText(messages.withSchemaInPrompt(schema), MAX_OUTPUT_TOKENS)
      withResponseFormat = false
    }
    return when (answer) {
      is AiResult.Failure -> ConnectionResult.Failed(answer.error)
      is AiResult.Success -> parse(answer.value.content, withResponseFormat, client)
    }
  }

  private fun parse(
    content: String,
    withResponseFormat: Boolean,
    client: ChatClient,
  ): ConnectionResult =
    try {
      val text = if (withResponseFormat) content else extractJsonObject(content)
      // The flag's value is irrelevant: a well-formed answer proves the provider responded.
      json.decodeFromString<PingAnswer>(text).ok
      ConnectionResult.Ok
    } catch (e: SerializationException) {
      ConnectionResult.Failed(
        invalidResponse("invalid ping JSON: ${e.message ?: "unknown parsing error"}", client),
      )
    }
}
