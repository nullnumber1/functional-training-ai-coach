package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.nullnumber1.aifit.features.workout.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Both run confirmations keep the shared neutral dismiss and error confirm in every theme. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunConfirmationDialogColorsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `dismiss and confirm keep distinct colors in both palettes and themes for both dialogs`() {
    var settings by
      mutableStateOf(
        ThemeSettings(mode = ThemeMode.Light, palette = AppPalette.Classic),
      )
    var title by mutableStateOf(R.string.run_cancel_title)
    var body by mutableStateOf(R.string.run_cancel_body)
    var confirm by mutableStateOf(R.string.run_cancel_confirm)
    var expectedDismiss = Color.Unspecified
    var expectedConfirm = Color.Unspecified
    compose.setContent {
      AppTheme(settings) {
        expectedDismiss = MaterialTheme.colorScheme.onSurfaceVariant
        expectedConfirm = MaterialTheme.colorScheme.error
        Surface(Modifier.fillMaxWidth()) {
          RunConfirmationDialogContent(
            title = label(title),
            body = label(body),
            confirmLabel = label(confirm),
            onConfirm = {},
            onDismiss = {},
          )
        }
      }
    }

    listOf(AppPalette.Classic, AppPalette.Ember).forEach { palette ->
      listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        listOf(
            Triple(
              R.string.run_cancel_title,
              R.string.run_cancel_body,
              R.string.run_cancel_confirm,
            ),
            Triple(
              R.string.run_restart_title,
              R.string.run_restart_body,
              R.string.run_restart_confirm,
            ),
          )
          .forEach { (dialogTitle, dialogBody, dialogConfirm) ->
            settings = ThemeSettings(mode = mode, palette = palette)
            title = dialogTitle
            body = dialogBody
            confirm = dialogConfirm
            compose.waitForIdle()

            assertDestructiveDialogButtonColors(
              dismiss = compose.textColor(label(R.string.run_keep_workout)),
              confirm = compose.textColor(label(dialogConfirm)),
              expectedDismiss = expectedDismiss,
              expectedConfirm = expectedConfirm,
              palette = palette,
              mode = mode,
            )
          }
      }
    }
  }

  @Test
  fun `real alert dialog keeps distinct colors in both palettes and themes`() {
    val variants =
      listOf(
        Triple(R.string.run_cancel_title, R.string.run_cancel_body, R.string.run_cancel_confirm),
        Triple(
          R.string.run_restart_title,
          R.string.run_restart_body,
          R.string.run_restart_confirm,
        ),
      )
    var settings by
      mutableStateOf(
        ThemeSettings(mode = ThemeMode.Light, palette = AppPalette.Classic),
      )
    var variantIndex by mutableStateOf(0)
    var expectedDismiss = Color.Unspecified
    var expectedConfirm = Color.Unspecified
    compose.setContent {
      AppTheme(settings) {
        expectedDismiss = MaterialTheme.colorScheme.onSurfaceVariant
        expectedConfirm = MaterialTheme.colorScheme.error
        val (title, body, confirm) = variants[variantIndex]
        RunConfirmationDialog(
          title = label(title),
          body = label(body),
          confirmLabel = label(confirm),
          onConfirm = {},
          onDismiss = {},
        )
      }
    }

    listOf(AppPalette.Classic, AppPalette.Ember).forEach { palette ->
      listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        variants.forEachIndexed { index, (_, _, confirm) ->
          settings = ThemeSettings(mode = mode, palette = palette)
          variantIndex = index
          compose.waitForIdle()

          assertDestructiveDialogButtonColors(
            dismiss = compose.textColor(label(R.string.run_keep_workout)),
            confirm = compose.textColor(label(confirm)),
            expectedDismiss = expectedDismiss,
            expectedConfirm = expectedConfirm,
            palette = palette,
            mode = mode,
          )
        }
      }
    }
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
