package com.nullnumber1.aifit

import android.app.Application
import com.nullnumber1.aifit.widget.WidgetDataSource
import com.nullnumber1.aifit.widget.WidgetDataSourceOwner
import dev.zacsweers.metro.createGraphFactory

class AifitApp : Application(), WidgetDataSourceOwner {
  val graph: AppGraph by lazy { createGraphFactory<AppGraph.Factory>().create(this) }

  private val defaultWidgetUpdater: WidgetUpdater by lazy { glanceWidgetUpdater(this) }

  internal var widgetUpdaterOverride: WidgetUpdater? = null

  internal val widgetUpdater: WidgetUpdater
    get() = widgetUpdaterOverride ?: defaultWidgetUpdater

  override val widgetDataSource: WidgetDataSource by lazy {
    createWidgetDataSource(
      workouts = graph.workouts,
      clock = graph.clock(),
      zone = { graph.zone() },
    )
  }

  override fun onCreate() {
    super.onCreate()
    observeWorkoutsForWidget(
      workouts = graph.workouts,
      scope = graph.applicationScope,
      updater = WidgetUpdater { widgetUpdater.updateAll() },
    )
  }
}
