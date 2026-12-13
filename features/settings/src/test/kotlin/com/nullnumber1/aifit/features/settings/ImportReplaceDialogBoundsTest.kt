package com.nullnumber1.aifit.features.settings

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ImportReplaceDialogBoundsTest {
  @get:Rule val compose = createComposeRule()
  private val uri = "content://synthetic/backup"

  @Test fun `normal font keeps the dialog parts inside its bounds`() = checkBounds()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `double font keeps the dialog parts inside its bounds`() = checkBounds()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `narrow English screen keeps words whole`() = checkNarrowWords()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `narrow Russian screen keeps words whole`() = checkNarrowWords()

  private fun checkNarrowWords() {
    compose.setContent {
      AppTheme {
        ImportReplaceDialog(
          "content://com.synthetic.provider/backups/2026/12/settings-export.json",
          {},
          {},
        )
      }
    }
    compose.waitForIdle()
    compose.assertNoMidWordLineBreaks()
  }

  private fun checkBounds() {
    compose.setContent { AppTheme { ImportReplaceDialog(uri, {}, {}) } }
    compose.waitForIdle()

    val dialog = compose.onNodeWithTag(ImportReplaceTags.DIALOG).getBoundsInRoot()
    assertTrue(
      "the dialog has no size: $dialog",
      dialog.right > dialog.left && dialog.bottom > dialog.top,
    )
    val parts =
      listOf(
        "title" to compose.onNodeWithTag(ImportReplaceTags.TITLE).getBoundsInRoot(),
        "text" to compose.onNodeWithTag(ImportReplaceTags.TEXT).getBoundsInRoot(),
        "confirm" to compose.onNodeWithTag(ImportReplaceTags.CONFIRM).getBoundsInRoot(),
        "dismiss" to compose.onNodeWithTag(ImportReplaceTags.DISMISS).getBoundsInRoot(),
      )
    parts.forEach { (name, bounds) ->
      assertTrue(
        "$name is clipped horizontally: $bounds in $dialog",
        bounds.left >= dialog.left && bounds.right <= dialog.right,
      )
      assertTrue(
        "$name is clipped vertically: $bounds in $dialog",
        bounds.top >= dialog.top && bounds.bottom <= dialog.bottom,
      )
    }
    val confirm = parts.first { it.first == "confirm" }.second
    val dismiss = parts.first { it.first == "dismiss" }.second
    assertTrue(
      "the buttons overlap: $confirm and $dismiss",
      confirm.right <= dismiss.left || dismiss.right <= confirm.left,
    )
  }
}
