package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.island.IslandSegmentKey
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.today.BlockLine
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayActionTags
import com.nullnumber1.aifit.features.checkin.today.TodayScreen
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ENGLISH = "en-w411dp-h700dp-xxhdpi"
private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val LOW_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private const val TALL_WINDOW = "en-w411dp-h2400dp-xxhdpi"
private const val BLOCKS = 12

/** Acceptance tests of #640 on Today with a plan. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = ENGLISH)
class TodayTopEdgeAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var blockCount = BLOCKS
  private var error: GenerationErrorKind? = null

  private val stage =
    ScrollEdgeStage(compose, TodayActionTags.SCROLL) {
      TodayScreen(
        state = ready(),
        onOpenNext = {},
        onCheckin = {},
        onGenerateWithoutCheckin = {},
        onOpenSettings = {},
        onRetry = {},
      )
    }

  @Test
  fun `an error banner cut by the top edge fades into the background`() {
    error = GenerationErrorKind.Offline
    stage.open()
    stage.cutWithTopEdge {
      compose
        .onNodeWithText(string(R.string.today_error_title), useUnmergedTree = true)
        .fetchSemanticsNode()
    }

    EdgeThemes.forEach { (name, settings) ->
      stage.show(settings)
      stage.assertTopFades(name)
    }
  }

  @Test fun `content cut by the top edge fades into the background`() = assertTopFadesInEveryTheme()

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun `content cut by the top edge fades at font scale two`() = assertTopFadesInEveryTheme()

  @Test
  @Config(qualifiers = LOW_WINDOW)
  fun `content cut by the top edge fades in a low window beside a cutout`() =
    assertTopFadesInEveryTheme(sideCutout = true)

  @Test
  fun `the top fade goes when the content is back at its start`() {
    stage.open()
    stage.cutWithTopEdge(::cutContent)
    stage.assertTopFades("scrolled")

    stage.scrollToStart()

    stage.assertNoFade(FadeEdge.Top)
  }

  @Test
  fun `the top edge has no fade before scrolling`() {
    stage.open()

    stage.assertHasContentBelow()
    stage.assertNoFade(FadeEdge.Top)
  }

  @Test
  @Config(qualifiers = TALL_WINDOW)
  fun `content that fits has no fade at either edge`() {
    blockCount = 1
    stage.open()

    stage.assertNothingToScroll()
    stage.assertNoFade(FadeEdge.Top)
    stage.assertNoFade(FadeEdge.Bottom)
  }

  @Test fun `the bottom edge behaves as before`() = assertBottomAsBefore()

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun `the bottom edge behaves as before at font scale two`() = assertBottomAsBefore()

  private fun assertTopFadesInEveryTheme(sideCutout: Boolean = false) {
    stage.open(sideCutout)
    stage.cutWithTopEdge(::cutContent)

    EdgeThemes.forEach { (name, settings) ->
      stage.show(settings)
      stage.assertTopFades(name)
    }
  }

  private fun assertBottomAsBefore() {
    stage.open()
    stage.scrollToMiddle()
    EdgeThemes.forEach { (name, settings) ->
      stage.show(settings)
      stage.assertBottomFades(name)
    }

    stage.scrollToEnd()

    stage.assertNoFade(FadeEdge.Bottom)
  }

  /** The third row of the plan: the edge goes through its icon and its container. */
  private fun cutContent(): SemanticsNode =
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(IslandSegmentKey), useUnmergedTree = true)[2]
      .fetchSemanticsNode()

  private fun string(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun ready() =
    TodayUiState.Ready(
      next =
        NextWorkoutUi(
          id = "synthetic",
          title = "Synthetic strength",
          estimatedMinutes = 45,
          blocks = List(blockCount) { BlockLine(BlockKind.Strength, BlockFormat.Sets, it + 1) },
          inProgress = false,
        ),
      daysSinceLast = 3,
      generating = false,
      error = error,
    )
}
