package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.StreamUpdate
import kotlinx.serialization.json.JsonObject

/** Supplies the chat client bound to one AI configuration. */
fun interface ChatClientProvider {
  fun get(config: AiConfig): ChatClient
}

/**
 * Keeps one client per configuration: the same config reuses it, and a changed config retires the
 * previous client before creating a new one. A retired client is closed only after its last
 * in-flight call finishes, so changing settings during a stream cannot cut that stream off. A
 * closed client is never reused when its config comes back, because a config change already ended
 * its lifetime.
 */
class CachingChatClientProvider(private val create: (AiConfig) -> ChatClient) : ChatClientProvider {
  private var config: AiConfig? = null
  private var client: TrackedClient? = null

  @Synchronized
  override fun get(config: AiConfig): ChatClient {
    val current = client
    if (current != null && this.config == config) return current
    current?.retire()
    this.config = config
    return TrackedClient(create(config)).also { client = it }
  }

  /** Counts borrows so the transport outlives every call that already started on it. */
  private class TrackedClient(private val delegate: ChatClient) : ChatClient {
    private var inFlight = 0
    private var retired = false
    private var closed = false

    @Synchronized
    fun retire() {
      retired = true
      closeIfIdle()
    }

    private suspend fun <T> tracked(call: suspend () -> T): T {
      enter()
      try {
        return call()
      } finally {
        exit()
      }
    }

    @Synchronized
    private fun enter() {
      inFlight++
    }

    @Synchronized
    private fun exit() {
      inFlight--
      closeIfIdle()
    }

    @Synchronized
    private fun closeIfIdle() {
      if (retired && inFlight == 0 && !closed) {
        closed = true
        delegate.close()
      }
    }

    override fun close() = retire()

    override suspend fun complete(
      messages: List<ChatMessage>,
      schema: JsonObject,
      schemaName: String,
      maxTokens: Int,
    ): AiResult<ChatCompletion> = tracked {
      delegate.complete(messages, schema, schemaName, maxTokens)
    }

    override suspend fun completeText(messages: List<ChatMessage>, maxTokens: Int) = tracked {
      delegate.completeText(messages, maxTokens)
    }

    override suspend fun completeStream(
      messages: List<ChatMessage>,
      schema: JsonObject,
      schemaName: String,
      maxTokens: Int,
      onUpdate: suspend (StreamUpdate) -> Unit,
    ): AiResult<ChatCompletion> = tracked {
      delegate.completeStream(messages, schema, schemaName, maxTokens, onUpdate)
    }

    override suspend fun completeTextStream(
      messages: List<ChatMessage>,
      maxTokens: Int,
      onUpdate: suspend (StreamUpdate) -> Unit,
    ): AiResult<ChatCompletion> = tracked {
      delegate.completeTextStream(messages, maxTokens, onUpdate)
    }

    override fun errorDetail(text: String): String = delegate.errorDetail(text)
  }
}
