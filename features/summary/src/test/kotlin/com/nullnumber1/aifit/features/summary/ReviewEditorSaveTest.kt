package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Save of the review editor is a primary action: 64 dp high with an icon (#697, DESIGN.md). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewEditorSaveTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `save is a primary action`() = checkSave()

  @Test @Config(fontScale = 2f) fun `save is a primary action at double font size`() = checkSave()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `save is a primary action in Russian at double font size`() = checkSave()

  private fun checkSave() {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(run(), {}) } } }

    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    assertPrimaryAction()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("10:00")

    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsEnabled()
    assertPrimaryAction()
  }

  private fun assertPrimaryAction() {
    val save = compose.onNodeWithTag(ReviewEditors.SAVE).fetchSemanticsNode().boundsInRoot
    val icon =
      compose
        .onNodeWithTag(ReviewEditors.SAVE_ICON, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val minHeight = with(compose.density) { AppTheme.sizes.primaryAction.toPx() }
    assertTrue(save.height >= minHeight - 1f, "save is only ${save.height}px high")
    assertTrue(icon.width > 0f && icon.height > 0f, "the icon is not drawn: $icon")
    assertTrue(icon.left >= save.left && icon.right <= save.right, "$icon is outside $save")
  }

  private fun run() =
    ReviewRow(
      key = "s:0:0:0",
      title = ReviewTitle.Text("Outdoor run"),
      plan = ReviewValues(),
      actual = null,
      editor = ReviewEditorKind.Run,
    )
}
