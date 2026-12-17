package com.nullnumber1.aifit.features.history

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.progress.ProgressScreen
import com.nullnumber1.aifit.features.history.progress.strengthEmptyProgress
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The History header keeps one title at every scroll offset. M3 crossfades a copy in each of its
 * two rows, which drew the title twice and clipped the large copy at a partial collapse (#501).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w412dp-h891dp-xxhdpi", fontScale = 2f)
class HistoryTitleCollapseTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `one title at the strength hint offset on a wide screen`() = assertOneTitle()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `one title at the strength hint offset on a narrow screen`() = assertOneTitle()

  private fun assertOneTitle() {
    compose.setContent { AppTheme { ProgressScreen(strengthEmptyProgress, {}, {}) } }
    // Same offset as the progress_strength_empty_ru_large_font_light golden.
    compose.onNodeWithText(label(R.string.progress_strength_hint)).performScrollTo()
    compose.waitForIdle()

    val titles =
      compose
        .onAllNodes(hasText(label(R.string.history_title)), useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertEquals(1, titles.size, "the collapsing header drew ${titles.size} titles at once")

    val bar =
      compose
        .onNodeWithTag(HISTORY_TOP_BAR_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val switch =
      compose
        .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        .fetchSemanticsNode()
        .boundsInRoot
    val title = titles.single().boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(title.top >= bar.top - tolerance, "title starts above the top bar: $title in $bar")
    assertTrue(
      title.bottom <= switch.top + tolerance,
      "title is cut by the pinned switch: $title, switch $switch",
    )
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
