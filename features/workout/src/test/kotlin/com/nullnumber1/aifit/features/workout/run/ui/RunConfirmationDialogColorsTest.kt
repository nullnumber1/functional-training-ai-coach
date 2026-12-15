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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The destructive confirm of a run action is painted `error`, the dismiss keeps the default. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunConfirmationDialogColorsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `confirm uses the error color in both themes for both dialogs`() {
    var mode by mutableStateOf(ThemeMode.Light)
    var title by mutableStateOf(R.string.run_cancel_title)
    var body by mutableStateOf(R.string.run_cancel_body)
    var confirm by mutableStateOf(R.string.run_cancel_confirm)
    var expected = Color.Unspecified
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        expected = MaterialTheme.colorScheme.error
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

    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { theme ->
      listOf(
          Triple(R.string.run_cancel_title, R.string.run_cancel_body, R.string.run_cancel_confirm),
          Triple(
            R.string.run_restart_title,
            R.string.run_restart_body,
            R.string.run_restart_confirm,
          ),
        )
        .forEach { (dialogTitle, dialogBody, dialogConfirm) ->
          mode = theme
          title = dialogTitle
          body = dialogBody
          confirm = dialogConfirm
          compose.waitForIdle()

          val message = "$theme, $dialogConfirm"
          assertEquals(expected, textColor(label(confirm)), "confirm, $message")
          assertNotEquals(
            expected,
            textColor(label(R.string.run_keep_workout)),
            "dismiss, $message",
          )
        }
    }
  }

  @Test
  fun `real alert dialog uses the error color for confirm and keeps dismiss unchanged`() {
    val variants =
      listOf(
        Triple(R.string.run_cancel_title, R.string.run_cancel_body, R.string.run_cancel_confirm),
        Triple(
          R.string.run_restart_title,
          R.string.run_restart_body,
          R.string.run_restart_confirm,
        ),
      )
    var mode by mutableStateOf(ThemeMode.Light)
    var variantIndex by mutableStateOf(0)
    var expected = Color.Unspecified
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        expected = MaterialTheme.colorScheme.error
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

    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { theme ->
      variants.forEachIndexed { index, (_, _, confirm) ->
        mode = theme
        variantIndex = index
        compose.waitForIdle()

        val message = "$theme, ${label(confirm)}"
        assertEquals(expected, textColor(label(confirm)), "confirm, $message")
        assertNotEquals(
          expected,
          textColor(label(R.string.run_keep_workout)),
          "dismiss, $message",
        )
      }
    }
  }

  /** The colour drawn by the text node, not the colour declared on its button. */
  private fun textColor(text: String): Color {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onNodeWithText(text)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertEquals(true, laidOut, text)
    return results.single().layoutInput.style.color
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
