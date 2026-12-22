package com.nullnumber1.aifit

import android.app.Application
import android.content.res.Configuration
import com.nullnumber1.aifit.core.ai.debrief.ProcessPendingDebriefs
import com.nullnumber1.aifit.core.ai.debrief.observePendingDebriefs
import com.nullnumber1.aifit.core.data.workout.PendingDebriefProcessorOwner
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelOwner
import com.nullnumber1.aifit.widget.WidgetDataSource
import com.nullnumber1.aifit.widget.WidgetDataSourceOwner
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AifitApp :
  Application(), WidgetDataSourceOwner, PendingDebriefProcessorOwner, SpeechModelOwner {
  val graph: AppGraph by lazy { createGraphFactory<AppGraph.Factory>().create(this) }

  /** The job service runs after a process restart, so it reads the manager through this. */
  override val speechModels: SpeechModelManager
    get() = graph.speechModels

  private val defaultWidgetUpdater: WidgetUpdater by lazy { glanceWidgetUpdater(this) }

  internal var widgetUpdaterOverride: WidgetUpdater? = null

  internal val widgetUpdater: WidgetUpdater
    get() = widgetUpdaterOverride ?: defaultWidgetUpdater

  /** One instance for the automatic trigger and the manual action in History detail (F19). */
  override val pendingDebriefProcessor by lazy {
    ProcessPendingDebriefs(
      graph.workouts,
      graph.settings,
      graph.catalog,
      graph.chatClients,
      graph.networkStatus,
    )
  }

  override val widgetDataSource: WidgetDataSource by lazy {
    createWidgetDataSource(
      workouts = graph.workouts,
      clock = graph.clock(),
      zone = { graph.zone() },
      appearance = { graph.settings.appearance.first() },
    )
  }

  /** Schedules or cancels the refresh after midnight, see [WidgetMidnightRefresh]. */
  override fun onPinnedWidgetsChanged() {
    WidgetMidnightRefresh.sync(this, now = graph.clock().now(), zone = graph.zone())
  }

  private val widgetConfiguration by lazy {
    MutableStateFlow(resources.configuration.toWidgetConfiguration())
  }

  private val refreshedWidgetConfiguration by lazy { MutableStateFlow(widgetConfiguration.value) }

  /**
   * Refreshes the pinned widgets if the resources have a configuration that the widgets do not know
   * yet. A configuration that [onConfigurationChanged] already reported is not refreshed again. The
   * result waits for the end of the refresh. Main thread only, like [onConfigurationChanged].
   */
  internal fun refreshWidgetsForConfiguration(): WidgetUpdater {
    readWidgetConfiguration()
    return WidgetUpdater { awaitWidgetRefresh(widgetConfiguration, refreshedWidgetConfiguration) }
  }

  /**
   * Always reads the resources: they put the best supported language first, and the configuration
   * that the system reports keeps the order of the user, so the two can differ for one setting.
   */
  private fun readWidgetConfiguration() {
    widgetConfiguration.value = resources.configuration.toWidgetConfiguration()
  }

  override fun onCreate() {
    super.onCreate()
    SpeechDownloads.install(this)
    observeWorkoutsForWidget(
      workouts = graph.workouts,
      scope = graph.applicationScope,
      updater = WidgetUpdater { widgetUpdater.updateAll() },
    )
    observeAppearanceForWidget(
      appearance = graph.settings.appearance,
      scope = graph.applicationScope,
      updater = WidgetUpdater { widgetUpdater.updateAll() },
    )
    observeConfigurationForWidget(
      configuration = widgetConfiguration,
      refreshed = refreshedWidgetConfiguration,
      scope = graph.applicationScope,
      updater = WidgetUpdater { widgetUpdater.updateAll() },
    )
    graph.applicationScope.launch { onPinnedWidgetsChanged() }
    observePendingDebriefs(graph.networkStatus, pendingDebriefProcessor, graph.applicationScope)
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    readWidgetConfiguration()
  }
}
