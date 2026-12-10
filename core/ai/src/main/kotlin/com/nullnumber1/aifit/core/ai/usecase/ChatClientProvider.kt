package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.ChatClient

/** Supplies the chat client bound to one AI configuration. */
fun interface ChatClientProvider {
  fun get(config: AiConfig): ChatClient
}

/**
 * Keeps one client per configuration: the same config reuses it, and a changed config closes the
 * previous client before creating a new one. A closed client is never reused when its config comes
 * back, because a config change already ended its lifetime.
 */
class CachingChatClientProvider(private val create: (AiConfig) -> ChatClient) : ChatClientProvider {
  private var config: AiConfig? = null
  private var client: ChatClient? = null

  @Synchronized
  override fun get(config: AiConfig): ChatClient {
    val current = client
    if (current != null && this.config == config) return current
    current?.close()
    this.config = config
    return create(config).also { client = it }
  }
}
