package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertDestructiveDialogButtonColors
import com.nullnumber1.aifit.core.ui.testing.textColor
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The import-replace confirmation keeps the shared neutral dismiss and error confirm. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ImportReplaceDialogColorsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `dismiss and confirm keep distinct colors in both palettes and themes`() {
    var settings by
      mutableStateOf(
        ThemeSettings(mode = ThemeMode.Light, palette = AppPalette.Classic),
      )
    var expectedDismiss = Color.Unspecified
    var expectedConfirm = Color.Unspecified
    compose.setContent {
      AppTheme(settings) {
        expectedDismiss = MaterialTheme.colorScheme.onSurfaceVariant
        expectedConfirm = MaterialTheme.colorScheme.error
        ImportReplaceDialog(SELECTED_URI, onConfirm = {}, onDismiss = {})
      }
    }

    listOf(AppPalette.Classic, AppPalette.Ember).forEach { palette ->
      listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        settings = ThemeSettings(mode = mode, palette = palette)
        compose.waitForIdle()

        assertDestructiveDialogButtonColors(
          dismiss = compose.textColor(label(R.string.settings_import_replace_dismiss)),
          confirm = compose.textColor(label(R.string.settings_import_replace_confirm)),
          expectedDismiss = expectedDismiss,
          expectedConfirm = expectedConfirm,
          palette = palette,
          mode = mode,
        )
      }
    }
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)

  private companion object {
    const val SELECTED_URI = "content://synthetic/backup"
  }
}
