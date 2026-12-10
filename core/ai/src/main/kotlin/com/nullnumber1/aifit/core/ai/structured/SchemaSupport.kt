package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.JsonObject

private const val BAD_REQUEST = 400
private val SCHEMA_MARKERS = listOf("response_format", "json_schema", "structured")

/** Instruction that makes a plain-text answer follow the schema in the prompt (§5.2). */
internal const val SCHEMA_IN_PROMPT =
  "Answer with one JSON object that matches this JSON Schema, with no text before or after it:"

/**
 * True only when a 400 rejection names the schema request itself. A bad API key, an unknown model
 * or a malformed plan produce other 400 bodies and must keep the existing error behaviour.
 */
fun isSchemaUnsupported(error: AiError): Boolean =
  error is AiError.Http &&
    error.status == BAD_REQUEST &&
    SCHEMA_MARKERS.any { marker -> error.body.contains(marker, ignoreCase = true) }

/** Puts the exact schema block at the end of the last user message of a fallback request. */
internal fun List<ChatMessage>.withSchemaInPrompt(schema: JsonObject): List<ChatMessage> {
  val index = indexOfLast { it.role == ChatRole.USER }
  require(index >= 0) { "a structured request needs at least one user message" }
  val last = this[index]
  val withSchema =
    last.copy(
      content =
        buildString {
          append(last.content)
          append("\n\n")
          append(SCHEMA_IN_PROMPT)
          append("\n")
          append(schema)
        },
    )
  return toMutableList().also { it[index] = withSchema }
}

/**
 * Remembers provider and model pairs that rejected `response_format` (§5.2). Kept in process memory
 * only: a new process probes the provider again, and a settings connection check never consults or
 * changes this record.
 */
class SchemaSupportCache {
  private val unsupported = ConcurrentHashMap.newKeySet<Pair<String, String>>()

  fun isUnsupported(baseUrl: String, model: String): Boolean =
    unsupported.contains(baseUrl to model)

  fun markUnsupported(baseUrl: String, model: String) {
    unsupported += baseUrl to model
  }

  companion object {
    /** One record per process, shared by generation and feedback rework. */
    val processWide = SchemaSupportCache()
  }
}
