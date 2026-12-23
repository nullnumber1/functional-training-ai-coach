package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.preview.PreviewActionTags
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val CONFIRM_LAND = "w891dp-h411dp-land-xxhdpi"
private const val CONFIRM_SPLIT = "w411dp-h450dp-xxhdpi"
private const val LAST_BLOCK = 3

/**
 * Acceptance tests of #693, break scenario 3: an exercise of the coach could not be added to the
 * catalog. The whole error and its Dismiss are visible where the owner has just tapped, without
 * another scroll.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$CONFIRM_LAND")
class LowWindowConfirmErrorAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val field = TextFieldState()
  private var failed by mutableStateOf(false)
  private var attempts = 0
  private var dismissals = 0

  /** The preview also measures a copy of its actions that is never placed. */
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test fun `the error is visible in landscape`() = assertErrorVisible(block = 0)

  @Test
  @Config(qualifiers = "ru-$CONFIRM_LAND")
  fun `the error is visible in Russian landscape`() = assertErrorVisible(block = 0)

  @Test
  @Config(fontScale = 2f)
  fun `the error is visible in landscape at double font`() = assertErrorVisible(block = 0)

  @Test
  @Config(qualifiers = "ru-$CONFIRM_LAND", fontScale = 2f)
  fun `the error is visible in Russian landscape at double font`() = assertErrorVisible(block = 0)

  @Test
  @Config(qualifiers = "en-$CONFIRM_SPLIT")
  fun `the error is visible in a short window`() = assertErrorVisible(block = 0)

  @Test
  @Config(qualifiers = "ru-$CONFIRM_SPLIT", fontScale = 2f)
  fun `the error is visible in a short Russian window at double font`() =
    assertErrorVisible(block = 0)

  @Test
  fun `the error of the last block is visible in landscape`() =
    assertErrorVisible(block = LAST_BLOCK)

  @Test
  fun `the error of a second attempt is visible again`() {
    open()
    fail(block = 0)
    assertErrorWhole()

    fail(block = LAST_BLOCK)
    assertErrorWhole()

    fail(block = 0)
    assertErrorWhole()
    assertEquals(3, attempts)
  }

  @Test
  fun `the visible error is dismissed without a scroll`() {
    open()
    fail(block = 0)
    assertErrorWhole()

    compose.onNode(dismiss()).performClick()
    compose.waitForIdle()

    assertEquals(1, dismissals)
    assertEquals(0, nodes(error()).size, "the dismissed error is still shown")
  }

  @Test
  @Config(qualifiers = "en-w891dp-h480dp-land-xxhdpi")
  fun `the error stays visible in a window of 480 dp`() = assertErrorVisible(block = 0)

  private fun assertErrorVisible(block: Int) {
    open()
    assertEquals(0, nodes(error()).size, "setup: an error before the attempt")

    fail(block)

    assertEquals(1, attempts, "setup: attempts")
    assertErrorWhole()
    compose.assertScreenLayout()
  }

  /** The owner scrolls to the exercise and taps; the answer comes later, as from the storage. */
  private fun fail(block: Int) {
    add(block).performScrollTo()
    compose.waitForIdle()
    add(block).performClick()
    compose.waitForIdle()
    compose.runOnIdle { failed = true }
    compose.waitForIdle()
  }

  private fun assertErrorWhole() {
    assertWhole(nodes(error()), "the error")
    assertWhole(nodes(dismiss()), "Dismiss")
  }

  private fun assertWhole(found: List<SemanticsNode>, what: String) {
    val window = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().boundsInRoot
    assertTrue(
      found.any { node ->
        val bounds = node.boundsInRoot
        bounds.height >= node.size.height - 1f &&
          bounds.width >= node.size.width - 1f &&
          bounds.top >= window.top &&
          bounds.bottom <= window.bottom
      },
      "$what is not whole in $window: ${found.map { "${it.boundsInRoot} of ${it.size}" }}",
    )
  }

  private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
    compose.onAllNodes(matcher).fetchSemanticsNodes()

  private fun error(): SemanticsMatcher = hasText(label(R.string.preview_confirm_error)) and placed

  private fun dismiss(): SemanticsMatcher =
    hasContentDescription(label(R.string.preview_dismiss_confirm_error)) and
      hasClickAction() and
      placed

  private fun add(block: Int): SemanticsNodeInteraction =
    compose.onNode(
      hasText(label(R.string.preview_add_to_catalog)) and
        hasClickAction() and
        hasAnyAncestor(hasTestTag(PreviewActionTags.block(block))),
    )

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun open() {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            content(failed),
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ ->
              attempts++
              failed = false
            },
            field,
            {},
            {
              dismissals++
              failed = false
            },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    fun content(failed: Boolean) =
      PreviewUiState.Content(
        title = "Full body",
        rationale = "Push and pull in balance.",
        estimatedMinutes = 45,
        blocks = List(LAST_BLOCK + 1, ::block),
        feedback = "",
        reworking = false,
        reworkError = null,
        confirmError = failed,
      )

    fun block(index: Int) =
      BlockUi(
        index = index,
        kind = BlockKind.Strength,
        format = BlockFormat.Sets,
        timer = TimerSpec(null, null, null, null, null, null),
        items =
          listOf(
            ItemUi(
              0,
              "Bird dog $index",
              Item(null, null, 3, 8, null, null, null, null, null, null),
              suggestion = true,
            ),
          ),
        note = null,
        completed = false,
        locked = false,
      )
  }
}
