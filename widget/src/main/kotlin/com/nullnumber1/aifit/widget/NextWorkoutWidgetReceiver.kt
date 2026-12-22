package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class NextWorkoutWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = NextWorkoutWidget()

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    (context.applicationContext as? WidgetDataSourceOwner)?.onPinnedWidgetsChanged()
  }
}
