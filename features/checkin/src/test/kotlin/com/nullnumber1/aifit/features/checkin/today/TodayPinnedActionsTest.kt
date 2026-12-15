package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** From fontScale 1.5 the pinned actions must not eat the workout's viewport (Map #5). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class TodayPinnedActionsTest {
  @get:Rule val compose = createComposeRule()

  // The measurement copy of the actions is never placed; only the placed node is on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  @Config(fontScale = 2f)
  fun `large font moves secondary actions into the scroll`() = checkPlacement(split = true)

  @Test
  @Config(fontScale = 1f)
  fun `normal font keeps the current pinned layout`() = checkPlacement(split = false)

  // The threshold is 1.5, not 2: between them the workout is already cut by the pinned actions.
  @Test
  @Config(fontScale = 1.5f)
  fun `font scale one and a half also moves secondary actions into the scroll`() =
    checkPlacement(split = true)

  private fun checkPlacement(split: Boolean) {
    val state =
      TodayUiState.Ready(
        NextWorkoutUi(
          "synthetic-workout",
          "Air Runner Intervals",
          45,
          listOf(
            BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
            BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
            BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 4),
          ),
          false,
        ),
        5,
        false,
        null,
        DayPart.Evening,
      )
    compose.setContent { AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } } }
    compose.waitForIdle()

    val scroll =
      compose.onNodeWithTag(TodayActionTags.SCROLL, useUnmergedTree = true).fetchSemanticsNode()
    val pinned =
      compose.onNodeWithTag(TodayActionTags.PINNED, useUnmergedTree = true).fetchSemanticsNode()
    val start = node(label(R.string.today_start))
    val generate = node(label(R.string.today_generate_new))
    val run = node(label(R.string.today_start_run))

    assertTrue("Start is not pinned", start.isInside(pinned))
    assertTrue(
      "secondary actions must keep their order",
      generate.boundsInRoot.bottom <= run.boundsInRoot.top,
    )
    if (split) {
      assertTrue("Generate a new one is still pinned", !generate.isInside(pinned))
      assertTrue("Start a run is still pinned", !run.isInside(pinned))
      assertTrue("Generate a new one is outside the scroll", generate.isInside(scroll))
      assertTrue("Start a run is outside the scroll", run.isInside(scroll))
      val pinnedHeight = pinned.boundsInRoot.height
      val windowHeight = compose.onRoot().fetchSemanticsNode().size.height.toFloat()
      assertTrue(
        "pinned area takes ${pinnedHeight / windowHeight} of the window",
        pinnedHeight <= windowHeight * 0.25f,
      )
    } else {
      assertTrue("Generate a new one left the pinned area", generate.isInside(pinned))
      assertTrue("Start a run left the pinned area", run.isInside(pinned))
      assertTrue("secondary actions appeared in the scroll", !generate.isInside(scroll))
    }
  }

  private fun label(id: Int): String = context.getString(id)

  private fun node(text: String): SemanticsNode =
    compose.onNode(hasText(text) and placed, useUnmergedTree = true).fetchSemanticsNode()

  private fun SemanticsNode.isInside(ancestor: SemanticsNode): Boolean {
    var current: SemanticsNode? = this
    while (current != null) {
      if (current.id == ancestor.id) return true
      current = current.parent
    }
    return false
  }
}
