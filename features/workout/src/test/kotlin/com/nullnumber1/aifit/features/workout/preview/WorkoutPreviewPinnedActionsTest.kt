package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** From fontScale 1.5 the rework field leaves the pinned area and the plan keeps its viewport. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class WorkoutPreviewPinnedActionsTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val theme = mutableStateOf(ThemeSettings())

  // A measurement copy of the actions is never placed; only the placed node is on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test
  @Config(fontScale = 2f)
  fun `large font moves the rework field into the scroll`() = checkPlacement(split = true)

  @Test
  @Config(fontScale = 1.5f)
  fun `font scale one and a half also moves the rework field into the scroll`() =
    checkPlacement(split = true)

  @Test
  @Config(fontScale = 1f)
  fun `normal font keeps the rework field pinned`() = checkPlacement(split = false)

  @Test
  @Config(fontScale = 2f)
  fun `collapsed title keeps the compact style and breaks only between words`() {
    setContent()
    val expandedSize = fontSize(PREVIEW_TITLE_EXPANDED)
    compose.onNodeWithText(LAST_ITEM, useUnmergedTree = true).performScrollTo()
    compose.waitForIdle()

    val collapsed = tagged(PREVIEW_TITLE_COLLAPSED)
    assertTrue("collapsed title is not placed", collapsed.layoutInfo.isPlaced)
    assertTrue(
      "collapsed title keeps the expanded size",
      fontSize(PREVIEW_TITLE_COLLAPSED) < expandedSize,
    )
    val titleLayout = titleLayout(PREVIEW_TITLE_COLLAPSED)
    val visibleEnd = titleLayout.getLineEnd(titleLayout.lineCount - 1, visibleEnd = true)
    assertTrue(
      "collapsed title must keep every word: $visibleEnd of ${TITLE.length} characters",
      visibleEnd == TITLE.length,
    )
    compose.assertNoMidWordLineBreaks()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_collapsed_title_ru_font_2.png")
  }

  @Test
  @Config(fontScale = 1f)
  fun `scroll edges meet their neighbours at font scale one`() = checkScrollEdges()

  @Test
  @Config(fontScale = 2f)
  fun `scroll edges meet their neighbours at font scale two`() = checkScrollEdges()

  @Test
  @Config(qualifiers = "en-w411dp-h914dp-420dpi", fontScale = 1f)
  fun `scroll edges leave no line at the density of a Pixel 7`() = checkScrollEdges()

  @Test
  @Config(qualifiers = "ru-w411dp-h914dp-420dpi", fontScale = 2f)
  fun `scroll edges leave no line at the density of a Pixel 7 and font scale two`() =
    checkScrollEdges()

  @Test
  @Config(fontScale = 1f)
  fun `scrolled header keeps the tonal background`() {
    setContent(content().copy(blocks = List(8) { block(it, "Упражнение $it") }))
    compose.onNodeWithText("Упражнение 4").performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose.onRoot().captureRoboImage("src/test/screenshots/workout_preview_ru_scrolled_light.png")
  }

  private fun checkScrollEdges() {
    setContent(content().copy(blocks = List(8) { block(it, "Упражнение $it") }))
    compose.assertScrollEdgeFade(
      PreviewActionTags.SCROLL,
      PreviewActionTags.APP_BAR,
      FadeEdge.Top,
    )
    compose.assertScrollEdgeFade(
      PreviewActionTags.SCROLL,
      PreviewActionTags.PINNED,
      FadeEdge.Bottom,
    )
  }

  private fun checkPlacement(split: Boolean) {
    setContent()
    val scroll = tagged(PreviewActionTags.SCROLL)
    val pinned = tagged(PreviewActionTags.PINNED)
    val rework = tagged(PreviewActionTags.REWORK)
    val start = textNode(label(R.string.preview_start_workout))
    val reworkAction = textNode(label(R.string.preview_rework))
    val lastItem = textNode(LAST_ITEM)

    assertTrue("start action is not pinned", start.isInside(pinned))
    assertTrue("rework button left its field", reworkAction.isInside(rework))
    assertTrue(
      "rework field must follow the blocks",
      lastItem.boundsInRoot.bottom <= rework.boundsInRoot.top,
    )
    if (split) {
      assertTrue("rework field is still pinned", !rework.isInside(pinned))
      assertTrue("rework field is outside the scroll", rework.isInside(scroll))
      val pinnedHeight = pinned.boundsInRoot.height
      val windowHeight = compose.onRoot().fetchSemanticsNode().size.height.toFloat()
      assertTrue(
        "pinned area takes ${pinnedHeight / windowHeight} of the window",
        pinnedHeight <= windowHeight * 0.25f,
      )
      // The moved field uses the scroll container's own inset, not a second horizontal padding.
      compose.onNodeWithText(label(R.string.preview_rework)).performScrollTo()
      compose.waitForIdle()
      val viewportLeft = tagged(PreviewActionTags.SCROLL).boundsInRoot.left
      val expectedLeft = viewportLeft + with(compose.density) { AppTheme.spacing.l.toPx() }
      val reworkLeft =
        compose.onNodeWithTag(PreviewActionTags.REWORK).fetchSemanticsNode().boundsInRoot.left
      assertTrue(
        "rework field is inset more than the plan content: $reworkLeft vs $expectedLeft",
        kotlin.math.abs(reworkLeft - expectedLeft) <= 1f,
      )
    } else {
      assertTrue("rework field left the pinned area", rework.isInside(pinned))
      assertTrue("rework field appeared in the scroll", !rework.isInside(scroll))
    }
  }

  private fun setContent(state: PreviewUiState.Content = content()) {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          WorkoutPreviewScreen(
            state,
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            rememberTextFieldState(state.feedback),
            {},
            {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun tagged(tag: String): SemanticsNode =
    compose.onNode(hasTestTag(tag) and placed, useUnmergedTree = true).fetchSemanticsNode()

  private fun textNode(text: String): SemanticsNode =
    compose.onNode(hasText(text) and placed, useUnmergedTree = true).fetchSemanticsNode()

  private fun titleLayout(tag: String): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val action = checkNotNull(tagged(tag).config[SemanticsActions.GetTextLayoutResult].action)
    val laidOut = action(results)
    assertEquals(true, laidOut)
    return results.single()
  }

  private fun fontSize(tag: String): Float = titleLayout(tag).layoutInput.style.fontSize.value

  private fun label(resId: Int): String = context.getString(resId)

  private fun SemanticsNode.isInside(ancestor: SemanticsNode): Boolean {
    var current: SemanticsNode? = this
    while (current != null) {
      if (current.id == ancestor.id) return true
      current = current.parent
    }
    return false
  }

  private companion object {
    const val TITLE = "Приседания, жим стоя и кузнечные махи"
    const val LAST_ITEM = "Последнее упражнение"

    fun content() =
      PreviewUiState.Content(
        title = TITLE,
        rationale = "Сбалансируйте движения в одном занятии.",
        estimatedMinutes = 45,
        blocks = listOf(block(0, "Приседание со штангой"), block(1, LAST_ITEM)),
        feedback = "",
        reworking = false,
        reworkError = null,
      )

    fun block(index: Int, name: String) =
      BlockUi(
        index = index,
        kind = BlockKind.Strength,
        format = BlockFormat.Sets,
        timer = TimerSpec(null, null, null, null, null, null),
        items =
          listOf(
            ItemUi(
              0,
              name,
              Item("synthetic", null, 3, 8, null, null, null, null, null, null),
              false,
            ),
          ),
        note = null,
        completed = false,
        locked = false,
      )
  }
}
