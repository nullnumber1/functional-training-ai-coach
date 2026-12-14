package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertFailsWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Behaviour of the theme driver: it recomposes every variant, attributes failures and restores. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ContrastThemeVariantsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `the helper composes every variant and restores the original theme`() {
    val original = ThemeSettings(mode = ThemeMode.Light)
    val settings = mutableStateOf(original)
    val seen = mutableListOf<ThemeSettings>()
    compose.setContent {
      AppTheme(settings.value) {
        seen += settings.value
        Box(Modifier.fillMaxSize())
      }
    }
    compose.assertContrastGuardAcrossThemes(settings)
    assertTrue("composed themes: $seen", seen.containsAll(ContrastThemeVariants.ALL + original))
    assertEquals(original, settings.value)
  }

  @Test
  fun `a failing pair reports the theme that produced it and still restores it`() {
    val original = ContrastThemeVariants.PURE_BLACK
    val settings = mutableStateOf(original)
    compose.setContent {
      AppTheme(settings.value) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
          Text(
            text = "Low contrast",
            color =
              if (settings.value == ContrastThemeVariants.VIBRANT_LIGHT) Color(0xFF777777)
              else Color.White,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
    val failure =
      assertFailsWith<IllegalStateException> { compose.assertContrastGuardAcrossThemes(settings) }
    assertTrue(
      failure.message ?: "no failure message",
      failure.message?.contains("mode=Light, palette=Ember") == true,
    )
    assertEquals(original, settings.value)
  }
}
