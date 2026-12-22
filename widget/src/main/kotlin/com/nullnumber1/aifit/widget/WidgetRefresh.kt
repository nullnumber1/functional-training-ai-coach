package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.glance.state.GlanceStateDefinition
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Marks one update request. It has no `equals` on purpose: a running Glance session reads its state
 * again on every update, and a new instance is what makes the content notice the request.
 */
internal class WidgetRefresh

/**
 * Turns each update of a running session into a new [WidgetRefresh]. Nothing is stored: the widget
 * reads its data from [WidgetDataSource].
 */
internal object WidgetRefreshDefinition : GlanceStateDefinition<WidgetRefresh> {
  /** Earlier versions kept empty preferences here; Glance deletes the file with the widget. */
  override fun getLocation(context: Context, fileKey: String): File =
    context.preferencesDataStoreFile(fileKey)

  /** Glance caches the store for the whole process, so it must not hold a [Context]. */
  override suspend fun getDataStore(context: Context, fileKey: String): DataStore<WidgetRefresh> =
    WidgetRefreshStore
}

private object WidgetRefreshStore : DataStore<WidgetRefresh> {
  override val data: Flow<WidgetRefresh> = flow { emit(WidgetRefresh()) }

  override suspend fun updateData(
    transform: suspend (t: WidgetRefresh) -> WidgetRefresh,
  ): WidgetRefresh = transform(WidgetRefresh())
}

/**
 * Counts the update requests of this process. A frame keeps the number it was loaded for, so a
 * session that ends knows whether its last request was drawn.
 */
internal object WidgetRequests {
  private val counter = AtomicLong()

  val latest: Long
    get() = counter.get()

  fun register() {
    counter.incrementAndGet()
  }
}

/**
 * Keeps the schemes of the last appearance. A palette takes seconds to compute in a background
 * process, longer than the five seconds that Glance leaves for an update at the end of a session,
 * so it must not be a part of every render. Wallpaper colors are read from the system each time.
 */
internal class WidgetSchemesCache(
  private val resolve: (Context, WidgetTheme) -> WidgetColorSchemes = { context, theme ->
    theme.colorSchemes(context)
  },
) {
  private var last: Pair<WidgetTheme, WidgetColorSchemes>? = null

  @Synchronized
  fun get(context: Context, theme: WidgetTheme): WidgetColorSchemes {
    if (theme.dynamicColor) return resolve(context, theme)
    val known = last?.takeIf { (resolved, _) -> resolved == theme }
    return known?.second ?: resolve(context, theme).also { last = theme to it }
  }
}

/**
 * One loaded state with its colors, for the update request number [request]. It has no `equals` on
 * purpose: strings and sizes are resolved again after a language or font scale change even when the
 * state is the same.
 */
internal class WidgetFrame(
  val state: WidgetState,
  val schemes: WidgetColorSchemes,
  val request: Long,
)

/** The frame of one session, shared by every size the launcher asks for. */
internal class WidgetFrames(first: WidgetFrame) {
  var current: WidgetFrame by mutableStateOf(first)
    private set

  private val loading = Mutex()
  private var loadedFor: WidgetRefresh? = null
  private var drawn: WidgetFrame? = null

  /** Loads a new frame unless [refresh] is the one the current frame was loaded for. */
  suspend fun follow(refresh: WidgetRefresh, load: suspend () -> WidgetFrame) {
    // Every size of the widget follows the same refresh; only one of them loads.
    loading.withLock {
      // The first frame is loaded before the content exists, so it belongs to the first request.
      val known = loadedFor ?: refresh.also { loadedFor = it }
      if (known === refresh) return
      val frame = load()
      loadedFor = refresh
      current = frame
    }
  }

  /** [frame] became the content of the widget. */
  fun onDrawn(frame: WidgetFrame) {
    drawn = frame
  }

  /**
   * Whether the session drew the widget, but not for the request number [latest]. A session that
   * drew nothing has failed, and another one would fail in the same way.
   */
  fun isBehind(latest: Long): Boolean = drawn?.let { it.request < latest } ?: false
}
