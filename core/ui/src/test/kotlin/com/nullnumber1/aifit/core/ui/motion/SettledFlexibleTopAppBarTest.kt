package com.nullnumber1.aifit.core.ui.motion

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val BAR_TAG = "bar"
private const val TITLE = "Настройки"
private const val SUBTITLE = "Тренер, оборудование, тема и резервная копия"

/** The settled bar is drawn exactly like the `LargeFlexibleTopAppBar` it replaces (#667). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class SettledFlexibleTopAppBarTest {
  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var reference by mutableStateOf(false)

  @Test fun `the expanded bar matches the Material bar`() = assertMatchesReference()

  @Test
  @Config(fontScale = 2f)
  fun `the expanded bar matches the Material bar at font scale two`() = assertMatchesReference()

  @Test fun expandedFont1() = capture("settled_flexible_top_app_bar_font_1")

  @Test @Config(fontScale = 2f) fun expandedFont2() = capture("settled_flexible_top_app_bar_font_2")

  private fun assertMatchesReference() {
    render()
    val settled = bar()
    compose.runOnIdle { reference = true }
    val material = bar()
    assertTrue(settled.sameAs(material), "the bar differs from LargeFlexibleTopAppBar")
  }

  private fun bar(): Bitmap {
    compose.waitForIdle()
    return compose.onNodeWithTag(BAR_TAG).captureToImage().asAndroidBitmap()
  }

  private fun capture(name: String) {
    render()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun render() {
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          val (scrollBehavior, settle) =
            rememberTwoRowsTopBar(showsContent = true, rememberScrollState())
          val colors = TopAppBarDefaults.topAppBarColors()
          Box(Modifier.testTag(BAR_TAG)) {
            if (reference) {
              LargeFlexibleTopAppBar(
                title = { Text(TITLE) },
                subtitle = { Text(SUBTITLE) },
                colors = colors,
              )
            } else {
              SettledFlexibleTopAppBar(
                title = { Text(TITLE) },
                subtitle = { Text(SUBTITLE) },
                settle = settle,
                scrollBehavior = scrollBehavior,
                colors = colors,
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }
}
