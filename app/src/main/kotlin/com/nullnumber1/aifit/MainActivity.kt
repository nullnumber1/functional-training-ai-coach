package com.nullnumber1.aifit

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.PaletteSetting
import com.nullnumber1.aifit.core.data.settings.ThemeModeSetting
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class MainActivity : ComponentActivity() {
  private var nextLaunchId = 0L
  private val widgetLaunch = MutableStateFlow<WidgetLaunchEvent?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    if (savedInstanceState == null) {
      dispatchWidgetIntent(intent)
    }
    setContent {
      val appearance by
        (application as AifitApp)
          .graph
          .settings
          .appearance
          .collectAsStateWithLifecycle(initialValue = null)
      val pendingLaunch by widgetLaunch.collectAsStateWithLifecycle()
      AppearanceGate(appearance) {
        AppNavigation(
          widgetLaunch = pendingLaunch,
          onWidgetLaunchHandled = { handledId ->
            widgetLaunch.update { current -> if (current?.id == handledId) null else current }
          },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    dispatchWidgetIntent(intent)
  }

  private fun dispatchWidgetIntent(intent: Intent?) {
    val launch = parseWidgetLaunch(intent) ?: return
    widgetLaunch.value = WidgetLaunchEvent(++nextLaunchId, launch)
  }
}

/**
 * Holds the content until DataStore reports the stored appearance. Painting defaults first would
 * flash the Classic light scheme and then cross-fade it to the saved dark or non-Classic theme.
 */
@Composable
internal fun AppearanceGate(
  appearance: AppearanceSettings?,
  content: @Composable () -> Unit,
) {
  if (appearance != null) AppTheme(appearance.toThemeSettings(), content)
}

@Preview(name = "Appearance gate")
@Composable
private fun AppearanceGatePreview() {
  AppearanceGate(AppearanceSettings(ThemeModeSetting.Dark, palette = PaletteSetting.Ocean)) {
    Surface { Text("Appearance", style = MaterialTheme.typography.bodyLarge) }
  }
}
