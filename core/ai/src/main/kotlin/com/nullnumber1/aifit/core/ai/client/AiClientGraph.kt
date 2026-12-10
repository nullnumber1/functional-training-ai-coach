package com.nullnumber1.aifit.core.ai.client

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.CloseableGraph
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.ExperimentalMetroApi
import dev.zacsweers.metro.GraphExtension
import dev.zacsweers.metro.OnGraphClose
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.engine.HttpClientEngine

/** Lifetime of one chat client: its graph shares a single scoped instance. */
abstract class AiScope private constructor()

/** Bindings shared by the production graph extension and test graphs. */
@BindingContainer
@ContributesTo(AiScope::class)
object AiClientBindings {
  @Provides
  @SingleIn(AiScope::class)
  fun chatClient(config: AiConfig, engine: HttpClientEngine): ChatClient =
    KtorChatClient(config, engine)
}

/**
 * Graph owning the chat client. Its factory is contributed to the app graph, so the root graph does
 * not change: callers create one extension per AI configuration and close it at scope end. Metro's
 * graph-lifecycle API is experimental; owning the HttpClient requires it.
 */
@OptIn(ExperimentalMetroApi::class)
@GraphExtension(AiScope::class)
interface AiClientGraph : CloseableGraph {
  val chatClient: ChatClient

  @OnGraphClose
  fun closeChatClient(client: ChatClient) {
    client.close()
  }

  @ContributesTo(AppScope::class)
  @GraphExtension.Factory
  fun interface Factory {
    fun create(@Provides config: AiConfig, @Provides engine: HttpClientEngine): AiClientGraph
  }
}
