package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.core.graphics.get
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ENGLISH = "en-w411dp-h700dp-xxhdpi"
private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val LOW_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private const val TALL_WINDOW = "en-w411dp-h2400dp-xxhdpi"
private const val TITLE = "Morning HILL"
private const val BLOCKS = 8
private const val FADE_DP = 24
private const val COLOR_TOLERANCE = 8

/** Acceptance tests of #640 on Summary. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = ENGLISH)
class SummaryTopEdgeAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var blocks =
    List(BLOCKS) { BlockSummary("Block $it", BlockRating.Ok, BlockKind.Strength) }

  private val stage =
    ScrollEdgeStage(compose, SummaryTags.SCROLL) {
      SummaryScreen(
        state = SummaryUiState(workoutTitle = TITLE, blocks = blocks, effort = 8),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = {},
        onDictate = {},
        onSave = {},
      )
    }

  /** The title touches the edge, so a fade left on at the start would dim its first line. */
  @Test
  fun `the title at the start keeps its full color`() {
    stage.open()

    val title = compose.onNodeWithText(TITLE).fetchSemanticsNode().boundsInRoot
    val bitmap = stage.capture()
    val columns = ceil(title.left).toInt() until floor(title.right).toInt()
    fun darkest(rows: IntRange) = rows.minOf { y -> columns.minOf { x -> bitmap[x, y].red() } }
    val whole = darkest(ceil(title.top).toInt() until floor(title.bottom).toInt())
    val middleOfFade = stage.viewport().top.toInt() + stage.px(FADE_DP / 2)
    val near = darkest(middleOfFade + stage.px(1)..middleOfFade + stage.px(2))

    assertTrue(near - whole <= COLOR_TOLERANCE, "red $near near the edge, $whole in the title")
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
    blocks = emptyList()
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

  /** The title of the first island: the edge goes through its icon and its container. */
  private fun cutContent(): SemanticsNode {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return compose
      .onNodeWithText(context.getString(R.string.summary_effort_label), useUnmergedTree = true)
      .fetchSemanticsNode()
  }

  private fun Int.red(): Int = this shr 16 and 0xFF
}
