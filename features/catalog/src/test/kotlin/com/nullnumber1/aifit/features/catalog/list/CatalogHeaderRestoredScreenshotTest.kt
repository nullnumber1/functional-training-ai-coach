package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.acceptance.HeaderLook
import com.nullnumber1.aifit.features.catalog.acceptance.HeaderStage
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Goldens of a scrolled Exercises screen recreated after a font size and language change (#667).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CatalogHeaderRestoredScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test fun restoredEnFont1() = capture(from = HeaderLook(2f, "ru"), to = HeaderLook(1f, "en"))

  @Test fun restoredEnFont2() = capture(from = HeaderLook(1f, "ru"), to = HeaderLook(2f, "en"))

  @Test fun restoredRuFont1() = capture(from = HeaderLook(2f, "en"), to = HeaderLook(1f, "ru"))

  @Test fun restoredRuFont2() = capture(from = HeaderLook(1f, "en"), to = HeaderLook(2f, "ru"))

  /** Enough rows to keep the list scrolled at every font size. */
  private val state =
    sampleCatalogContent().let { sample ->
      val row = sample.rows.first()
      sample.copy(
        rows = List(ROW_COUNT) { row.copy(id = "row_$it", name = "Exercise $it") },
        suggestions = emptyList(),
      )
    }

  private fun capture(from: HeaderLook, to: HeaderLook) {
    val stage =
      HeaderStage(compose) {
        AppTheme(settings.value) { Surface { CatalogContent(state, {}, {}, {}, {}, {}, {}, {}) } }
      }
    stage.open(from)
    compose.onNodeWithTag(EXERCISES_LIST_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()
    stage.recreate(to)

    listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark").forEach { (mode, suffix) ->
      settings.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      val name = "catalog_header_restored_${to.language}_font_${to.fontScale.toInt()}_$suffix"
      compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private companion object {
    const val ROW_COUNT = 30
  }
}
