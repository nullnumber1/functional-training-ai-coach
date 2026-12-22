package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The column of a form keeps the spacing between its fields. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FormColumnScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture("form_column_light", ThemeMode.Light)

  @Test fun dark() = capture("form_column_dark", ThemeMode.Dark)

  private fun capture(name: String, mode: ThemeMode) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          val scroll = rememberScrollState()
          FormColumn(
            Modifier.verticalScroll(scroll)
              .keepCursorClearOfFades(scroll)
              .padding(AppTheme.spacing.l)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
          ) {
            SectionHeader("Notes")
            OutlinedTextField(value = "Low ceiling", onValueChange = {})
            OutlinedTextField(value = "One 24 kg kettlebell", onValueChange = {})
          }
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
