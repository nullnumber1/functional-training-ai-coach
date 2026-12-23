package com.nullnumber1.aifit.features.history

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.HistoryRowUi
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import java.time.LocalDate
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Scrolled History: content passes under the pinned switch without a hard cut, because its top edge
 * is faded into the same background the switch is drawn on. The switch stays pinned.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi", fontScale = 2f)
class HistoryScrolledEdgeTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `workouts fade the top edge after several cards scroll under the switch`() {
    val listScroll = LazyListState()
    setWorkouts(listScroll)

    assertFadeApplied(viewportScrolls = false)
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Workout 25"))
    compose.waitForIdle()

    assertTrue(listScroll.firstVisibleItemIndex > 0, "the workouts list did not scroll")
    assertSwitchPinned()
    assertFadeApplied(viewportScrolls = true)
  }

  @Test
  fun `progress fades the top edge after charts scroll under the switch`() {
    val progressScroll = ScrollState(0)
    setProgress(progressScroll)

    assertFadeApplied(viewportScrolls = false)
    compose.onNodeWithText("Thruster").performScrollTo()
    compose.waitForIdle()

    assertTrue(progressScroll.value > 0, "the progress view did not scroll")
    assertSwitchPinned()
    assertFadeApplied(viewportScrolls = true)
  }

  @Test
  @Config(fontScale = 1f)
  fun `top fade meets the pinned switch at font scale one`() = checkTopFade()

  @Test fun `top fade meets the pinned switch at font scale two`() = checkTopFade()

  @Test
  @Config(fontScale = 1f)
  fun `progress top fade meets the pinned switch at font scale one`() =
    checkTopFade(progress = true)

  @Test
  fun `progress top fade meets the pinned switch at font scale two`() =
    checkTopFade(progress = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h914dp-420dpi")
  fun `progress top fade leaves no line at the density of a Pixel 7`() =
    checkTopFade(progress = true)

  /** The switch is pinned over the viewport and stays transparent on the tonal background. */
  private fun checkTopFade(progress: Boolean = false) {
    if (progress) setProgress(ScrollState(0)) else setWorkouts(LazyListState())
    compose.assertScrollEdgeFade(
      HISTORY_SCROLL_VIEWPORT_TAG,
      HISTORY_SWITCH_TAG,
      FadeEdge.Top,
    )
  }

  private fun setWorkouts(listScroll: LazyListState) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(manyRows()),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          listScrollState = listScroll,
        )
      }
    }
    compose.waitForIdle()
  }

  private fun setProgress(progressScroll: ScrollState) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sampleProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          progressScrollState = progressScroll,
        )
      }
    }
    compose.waitForIdle()
  }

  /** The switch stays pinned, so the fade is the only thing that softens the clipped top edge. */
  private fun assertSwitchPinned() {
    compose
      .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
      .assertIsDisplayed()
  }

  /** The viewport marks its top fade only while content is clipped under the switch. */
  private fun assertFadeApplied(viewportScrolls: Boolean) {
    val faded = compose.onNodeWithTag(HISTORY_SCROLL_VIEWPORT_TAG, useUnmergedTree = true)
    if (viewportScrolls) {
      assertTrue(
        faded.fetchSemanticsNode().config.getOrNull(ScrollEdgeFadeTop) == true,
        "scrolled content is cut by the switch without the scroll-edge fade",
      )
    } else {
      assertTrue(
        faded.fetchSemanticsNode().config.getOrNull(ScrollEdgeFadeTop) != true,
        "the top edge is faded before any content is clipped",
      )
    }
  }

  /** Enough rows for several cards to scroll under the switch at 914 dp and double font. */
  private fun manyRows(): List<HistoryRowUi> =
    List(30) { index ->
      HistoryRowUi(
        id = "row-$index",
        date = LocalDate.of(2026, 12, 28).minusDays(index.toLong()),
        title = "Workout $index",
        durationMinutes = 45,
        blockKinds = listOf(BlockKind.Strength),
        effort = 7,
        status = WorkoutStatus.Completed,
      )
    }
}
