package com.nullnumber1.aifit.widget

/** Everything one widget instance paints: the workout state and the appearance it follows. */
data class WidgetSnapshot(val state: WidgetState, val theme: WidgetTheme = WidgetTheme())

/** Supplies the widget snapshot; implemented by the Application in :app (connection ticket). */
fun interface WidgetDataSource {
  suspend fun load(): WidgetSnapshot
}

/** An Application that provides the widget its data source. */
interface WidgetDataSourceOwner {
  val widgetDataSource: WidgetDataSource

  /** Called on every widget broadcast, which includes adding and removing a pinned widget. */
  fun onPinnedWidgetsChanged() = Unit
}
