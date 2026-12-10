package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlinx.serialization.json.JsonObject

private class ClosableClient : ChatClient {
  var closes = 0
    private set

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = error("not used by these tests")

  override fun close() {
    closes++
  }
}

private fun config(key: String = "synthetic-key", model: String = "synthetic-model") =
  AiConfig("https://synthetic.invalid/v1", model, key)

private fun provider(created: MutableList<ClosableClient>) = CachingChatClientProvider {
  ClosableClient().also(created::add)
}

class CachingChatClientProviderTest {
  @Test
  fun `equal configs reuse the same client`() {
    val created = mutableListOf<ClosableClient>()
    val provider = provider(created)
    provider.get(config())
    val second = provider.get(config())
    assertSame(created.single(), second)
    assertEquals(0, created.single().closes)
  }

  @Test
  fun `changed config closes the old client and creates a new one`() {
    val created = mutableListOf<ClosableClient>()
    val provider = provider(created)
    provider.get(config())
    val second = provider.get(config(key = "another-synthetic-key"))
    assertNotSame(created[0], second)
    assertEquals(1, created[0].closes)
    assertEquals(0, created[1].closes)
    assertSame(second, provider.get(config(key = "another-synthetic-key")))
    assertEquals(2, created.size)
  }

  @Test
  fun `returning to an old config creates a fresh client`() {
    val created = mutableListOf<ClosableClient>()
    val provider = provider(created)
    provider.get(config())
    provider.get(config(model = "other-model"))
    val fresh = provider.get(config())
    assertNotSame(created[0], fresh)
    assertEquals(1, created[1].closes)
    assertEquals(0, created[2].closes)
    assertEquals(3, created.size)
  }
}
