package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.StreamUpdate
import com.nullnumber1.aifit.core.ai.client.Usage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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

/** A client whose stream stays in flight until the test releases the gate. */
private class GatedClient : ChatClient {
  val gate = CompletableDeferred<Unit>()
  var closes = 0
    private set

  var finished = false
    private set

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = error("not used by these tests")

  override suspend fun completeStream(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    gate.await()
    finished = true
    return AiResult.Success(ChatCompletion("synthetic answer", Usage(1, 1), "stop"))
  }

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
    val first = provider.get(config())
    val second = provider.get(config())
    assertSame(first, second)
    assertEquals(1, created.size)
    assertEquals(0, created.single().closes)
  }

  @Test
  fun `changed config closes the old client and creates a new one`() {
    val created = mutableListOf<ClosableClient>()
    val provider = provider(created)
    val first = provider.get(config())
    val second = provider.get(config(key = "another-synthetic-key"))
    assertNotSame(first, second)
    assertEquals(1, created[0].closes)
    assertEquals(0, created[1].closes)
    assertSame(second, provider.get(config(key = "another-synthetic-key")))
    assertEquals(2, created.size)
  }

  @Test
  fun `changed config closes a client with an active stream only after it finishes`() = runTest {
    val active = GatedClient()
    var creations = 0
    val provider = CachingChatClientProvider {
      creations++
      if (creations == 1) active else ClosableClient()
    }
    val client = provider.get(config())
    val stream = async {
      client.completeStream(emptyList(), JsonObject(emptyMap()), "test", 100)
    }
    runCurrent()
    assertFalse(active.finished)

    val replacement = provider.get(config(key = "another-synthetic-key"))
    assertNotSame(client, replacement)
    assertEquals(0, active.closes)
    assertFalse(active.finished)

    active.gate.complete(Unit)
    assertTrue(stream.await() is AiResult.Success)
    assertEquals(1, active.closes)
    assertEquals(2, creations)
  }

  @Test
  fun `returning to an old config creates a fresh client`() {
    val created = mutableListOf<ClosableClient>()
    val provider = provider(created)
    val first = provider.get(config())
    provider.get(config(model = "other-model"))
    val fresh = provider.get(config())
    assertNotSame(first, fresh)
    assertEquals(1, created[1].closes)
    assertEquals(0, created[2].closes)
    assertEquals(3, created.size)
  }
}
