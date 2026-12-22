package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.IslandContentInset
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The anchored empty hints start at the same content edge as the section titles above them. The
 * island is measured, not the caption: the caption sits at the row inset next to the anchor.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressEmptyHintAlignmentTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `empty hints share the section title edge in English`() = assertHintsAligned()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `empty hints share the section title edge at double font in English`() = assertHintsAligned()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `empty hints share the section title edge in Russian`() = assertHintsAligned()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `empty hints share the section title edge at double font in Russian`() = assertHintsAligned()

  private fun assertHintsAligned() {
    val state =
      mutableStateOf<ProgressUiState>(
        sampleProgress.copy(
          exercises = emptyList(),
          selectedExerciseId = null,
          metcons = emptyList(),
        ),
      )
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = state.value,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    compose.waitForIdle()
    assertAligned(R.string.progress_strength, R.string.progress_strength_hint)
    assertAligned(R.string.progress_metcons, R.string.progress_metcons_hint)

    state.value = sampleProgress.copy(selectedExerciseId = null, metcons = emptyList())
    compose.waitForIdle()
    assertAligned(R.string.progress_strength, R.string.progress_select_lift)
    compose.assertNoMidWordLineBreaks()
  }

  private fun assertAligned(titleRes: Int, hintRes: Int) {
    val hintLabel = label(hintRes)
    // A hint below the fold reports zero bounds until the scroll container brings it into view.
    compose.onNodeWithText(hintLabel).performScrollTo()
    compose.waitForIdle()
    val tolerance = with(compose.density) { 1.dp.toPx() }
    val titleLeft = textNode(label(titleRes)).fetchSemanticsNode().boundsInRoot.left
    val hintLeft = hintIsland(hintLabel).boundsInRoot.left
    assertTrue(
      abs(titleLeft - hintLeft) <= tolerance,
      "${label(titleRes)} starts at $titleLeft while ${label(hintRes)} island starts at $hintLeft",
    )
  }

  private fun textNode(text: String) = compose.onNode(hasText(text), useUnmergedTree = true)

  /** Climbs from the caption to the island row that anchors it. */
  private fun hintIsland(text: String): SemanticsNode {
    var node = textNode(text).fetchSemanticsNode()
    while (node.config.getOrNull(IslandContentInset) == null) {
      node = checkNotNull(node.parent) { "$text has no island ancestor" }
    }
    return node
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
