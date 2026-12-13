package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The delete action continues the row's supporting text, not an indented control. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
class SettingsSpeechDeleteAlignmentTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `delete label starts at the row text left edge`() {
    compose.setContent {
      AppTheme {
        Surface {
          SpeechSection(
            speech = SpeechModelUi.Failed(SpeechFailureUi.Network, 248_000_000L),
            onDownload = {},
            onCancel = {},
            onDelete = {},
            onConfirmDelete = {},
            onDismissDelete = {},
          )
        }
      }
    }
    compose.waitForIdle()

    val rowText =
      compose
        .onNodeWithTag(SettingsTags.SPEECH_ROW_TEXT, useUnmergedTree = true)
        .fetchSemanticsNode()
    val label =
      compose
        .onNodeWithTag(SettingsTags.SPEECH_DELETE_LABEL, useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue(
      "delete label ${label.boundsInRoot.left} differs from row text ${rowText.boundsInRoot.left}",
      abs(label.boundsInRoot.left - rowText.boundsInRoot.left) <= 1f,
    )

    val button = compose.onNodeWithTag(SettingsTags.SPEECH_DELETE).fetchSemanticsNode()
    val requiredHeight = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(
      "delete touch target is too short: ${button.boundsInRoot}",
      button.boundsInRoot.height >= requiredHeight - 1f,
    )
  }
}
