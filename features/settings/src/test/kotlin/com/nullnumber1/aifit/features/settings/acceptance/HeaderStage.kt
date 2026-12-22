package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.Density
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale

/** Font size and app language of a screen. */
internal data class HeaderLook(val fontScale: Float, val language: String) {
  companion object {
    val Small = HeaderLook(1f, "en")
    val Large = HeaderLook(2f, "ru")
  }
}

/** Draws [screen] in a [HeaderLook] and recreates it in another one from its saved state. */
internal class HeaderStage(
  private val compose: ComposeContentTestRule,
  private val screen: @Composable () -> Unit,
) {
  // Not snapshot state: a new look applies only to a screen composed anew, as after a recreation.
  private var look = HeaderLook.Small
  private var generation by mutableIntStateOf(0)
  private val restoration = StateRestorationTester(compose)

  /** Resources of the current look. */
  lateinit var context: Context
    private set

  /** A screen without any saved state. */
  fun open(next: HeaderLook) {
    look = next
    if (generation == 0) {
      generation = 1
      restoration.setContent { key(generation) { Host() } }
    } else {
      compose.runOnIdle { generation++ }
    }
    compose.waitForIdle()
  }

  /** The same screen after a change of the configuration or after process death. */
  fun recreate(next: HeaderLook) {
    look = next
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
  }

  @Composable
  private fun Host() {
    val current = look
    val base = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val configuration =
      remember(current) {
        Configuration(baseConfiguration).apply {
          setLocale(Locale.forLanguageTag(current.language))
          fontScale = current.fontScale
        }
      }
    val localized = remember(configuration) { base.createConfigurationContext(configuration) }
    context = localized
    CompositionLocalProvider(
      LocalContext provides localized,
      LocalResources provides localized.resources,
      LocalConfiguration provides configuration,
      LocalDensity provides Density(LocalDensity.current.density, current.fontScale),
    ) {
      AppTheme { Surface { screen() } }
    }
  }
}
