package com.nullnumber1.aifit.features.settings.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import java.io.IOException
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "settings_route_light")

  @Test fun dark() = capture(ThemeMode.Dark, "settings_route_dark")

  @Test fun errorLight() = capture(ThemeMode.Light, "settings_read_error_light", failing = true)

  @Test fun errorDark() = capture(ThemeMode.Dark, "settings_read_error_dark", failing = true)

  private fun capture(mode: ThemeMode, name: String, failing: Boolean = false) {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    val settings = if (failing) UnreadableSettings(deps) else deps
    val speech = FakeSpeechModelManager()
    val scope = CoroutineScope(Dispatchers.Unconfined)
    val viewModel =
      SettingsViewModel(
        settings,
        deps.profile,
        deps,
        deps.backup,
        ai,
        ai,
        SettingsPreviewDocumentIo(),
        Clock.System,
        ZoneId.of("UTC"),
        speechModels = speech,
        appScope = scope,
        speechDownloads = SpeechDownloadController(speech, scope),
        places = FakePlaces(),
        pool = FakePool(),
        carried = FakeCarried(),
      )
    val themeSettings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(themeSettings.value) { Surface { SettingsRoute(viewModel) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}

/** Synthetic failing DataStore read for the error-state screenshots. */
private class UnreadableSettings(delegate: SettingsRepository) : SettingsRepository by delegate {
  override val ai: Flow<AiSettings> = flow { throw IOException("synthetic DataStore failure") }
}
