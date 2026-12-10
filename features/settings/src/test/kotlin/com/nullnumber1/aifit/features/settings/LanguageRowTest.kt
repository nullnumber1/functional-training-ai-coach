package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
class LanguageRowTest {
  @get:Rule val compose = createComposeRule()

  /** Equal shares of the row clip the selected Cyrillic label; content-sized buttons do not. */
  @Test
  fun `every language label is whole at double font scale`() {
    val layouts = mutableMapOf<String, TextLayoutResult>()
    compose.setContent {
      AppTheme {
        Surface {
          LanguageRow(AppLocaleUi.Russian, {}) { label, result -> layouts[label] = result }
        }
      }
    }
    compose.waitForIdle()

    assertEquals(3, layouts.size)
    listOf("System", "English", "Русский").forEach { label ->
      val layout = checkNotNull(layouts[label]) { "$label was not laid out" }
      assertFalse("$label is clipped", layout.hasVisualOverflow)
      assertEquals("$label takes ${layout.lineCount} lines", 1, layout.lineCount)
    }
  }
}
