package com.nullnumber1.aifit.widget

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.glance.state.GlanceStateDefinition
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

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
  override val data: Flow<WidgetRefresh> = flow {
    trace("state read")
    emit(WidgetRefresh())
  }

  override suspend fun updateData(
    transform: suspend (t: WidgetRefresh) -> WidgetRefresh,
  ): WidgetRefresh = transform(WidgetRefresh())
}

/**
 * One loaded snapshot. It has no `equals` on purpose: strings and sizes are resolved again after a
 * language or font scale change even when the snapshot is the same.
 */
internal class WidgetFrame(val snapshot: WidgetSnapshot)

/** The frame of one session, shared by every size the launcher asks for. */
internal class WidgetFrames(first: WidgetFrame) {
  var current: WidgetFrame by mutableStateOf(first)
    private set

  private var loadedFor: WidgetRefresh? = null

  /** Loads a new frame unless [refresh] is the one the current frame was loaded for. */
  suspend fun follow(refresh: WidgetRefresh, load: suspend () -> WidgetFrame) {
    // The first frame is loaded before the content exists, so it belongs to the first request.
    val known = loadedFor ?: refresh.also { loadedFor = it }
    if (known === refresh) return
    val frame = load()
    loadedFor = refresh
    current = frame
  }
}
