package com.nullnumber1.aifit.widget

/** Supplies the widget state; implemented by the Application in :app (connection ticket). */
fun interface WidgetDataSource {
  suspend fun load(): WidgetState
}

/** An Application that provides the widget its data source. */
interface WidgetDataSourceOwner {
  val widgetDataSource: WidgetDataSource
}
