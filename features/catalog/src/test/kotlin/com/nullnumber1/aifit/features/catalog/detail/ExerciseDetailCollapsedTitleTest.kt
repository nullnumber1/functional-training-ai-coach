package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The pinned exercise name cuts a single line at the reading edge. A word boundary must never hide
 * the rest of the name: the whole line is kept and only its end fades, with room left before the
 * screen edge.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailCollapsedTitleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1f)
  fun `windmill cuts on a narrow window at normal font`() = checkCollapsed(WINDMILL)

  @Test fun `windmill cuts on a wide window at normal font`() = checkCollapsed(WINDMILL)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `windmill cuts on a narrow window at double font`() = checkCollapsed(WINDMILL)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `windmill cuts on a wide window at double font`() = checkCollapsed(WINDMILL)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 1f)
  fun `longest Russian name cuts on a narrow window at normal font`() = checkCollapsed(LONGEST_RU)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `longest Russian name cuts on a wide window at normal font`() = checkCollapsed(LONGEST_RU)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `longest Russian name cuts on a narrow window at double font`() = checkCollapsed(LONGEST_RU)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `longest Russian name cuts on a wide window at double font`() = checkCollapsed(LONGEST_RU)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 1f)
  fun `short name fits without overflow or fade`() = checkCollapsed(SHORT, expectedOverflow = false)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `short name fits at double font without overflow or fade`() =
    checkCollapsed(SHORT, expectedOverflow = false)

  private fun checkCollapsed(title: String, expectedOverflow: Boolean = true) {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(id = "audit", name = title),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }
    compose.waitForIdle()
    compose.onNodeWithText(FOOTER).performScrollTo()
    compose.waitForIdle()

    val node = compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED_TAG).fetchSemanticsNode()
    val layout = layout(node)
    assertEquals(1, layout.lineCount, "collapsed title must stay on one line")
    assertEquals(false, layout.layoutInput.softWrap, "collapsed title must not wrap")
    assertEquals(expectedOverflow, layout.hasVisualOverflow, "collapsed title overflow")
    if (expectedOverflow) {
      assertEquals(
        title.length,
        layout.getLineEnd(0, visibleEnd = true),
        "the line must hold the whole name so the edge cuts it sideways, not at a word",
      )
    }
    assertEquals(
      if (expectedOverflow) true else null,
      node.config.getOrNull(FadedOverflow),
      "collapsed title fade",
    )
    assertEquals(listOf(title), node.config[SemanticsProperties.Text].map { it.text })

    val inset = with(compose.density) { AppTheme.spacing.l.toPx() }
    val tolerance = with(compose.density) { 1.dp.toPx() }
    val windowRight = compose.onRoot().fetchSemanticsNode().boundsInRoot.right
    val titleRight = node.boundsInRoot.right
    assertTrue(
      windowRight - titleRight >= inset - tolerance,
      "collapsed title ends at $titleRight, closer than spacing.l to the $windowRight window edge",
    )
  }

  private fun layout(node: SemanticsNode): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
    return layouts.single()
  }

  private companion object {
    const val WINDMILL = "Advanced Kettlebell Windmill"
    const val LONGEST_RU =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    const val SHORT = "Air Bike"
    const val FOOTER = "Drive through your heels."
  }
}
