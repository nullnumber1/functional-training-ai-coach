package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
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

private const val LAST_BLOCK = 3

/** A failed "Add to catalog" is visible while the feedback field scrolls with the plan (#708). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewConfirmErrorTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private val field = TextFieldState()
  private var failed by mutableStateOf(false)
  private var fontScale by mutableFloatStateOf(2f)
  private var started = 0
  private var dismissed = 0

  // The screen also measures a copy of its actions that is never placed.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test fun errorLight() = capture(ThemeMode.Light, "workout_preview_confirm_error_en_font_2_light")

  @Test fun errorDark() = capture(ThemeMode.Dark, "workout_preview_confirm_error_en_font_2_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun errorRuLight() = capture(ThemeMode.Light, "workout_preview_confirm_error_ru_font_2_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun errorRuDark() = capture(ThemeMode.Dark, "workout_preview_confirm_error_ru_font_2_dark")

  @Test
  fun `the error of the last block keeps the plan in place and leaves Start usable`() {
    show()
    block(LAST_BLOCK).performScrollTo()
    compose.waitForIdle()
    val before = block(LAST_BLOCK).fetchSemanticsNode().positionInRoot

    fail()

    assertErrorAboveStart()
    assertEquals(before, block(LAST_BLOCK).fetchSemanticsNode().positionInRoot)
    compose.onNode(start).performClick()
    assertEquals(1, started)
    val item =
      compose.onNode(
        hasText("Bird dog $LAST_BLOCK", substring = true) and
          hasAnyAncestor(hasTestTag(PreviewActionTags.block(LAST_BLOCK))),
      )
    item.performScrollTo()
    compose.waitForIdle()
    assertWhole("the last item", item.fetchSemanticsNode())
  }

  @Test
  fun `the error is shown once also beside the scrolled feedback field`() {
    show()
    fail()

    compose.onNodeWithTag(PreviewActionTags.REWORK).performScrollTo()
    compose.waitForIdle()

    assertErrorAboveStart()
  }

  @Test
  fun `the error stays when the feedback field becomes pinned and scrolls again`() {
    show()
    fail()

    compose.runOnIdle { fontScale = 1f }
    assertErrorAboveStart()

    compose.runOnIdle { fontScale = 2f }
    assertErrorAboveStart()
  }

  @Test
  fun `a dismissed error is shown again after another failure`() {
    show()
    fail()

    compose.onNode(dismiss).performClick()
    compose.waitForIdle()
    assertEquals(1, dismissed)
    assertEquals(0, compose.onAllNodes(error).fetchSemanticsNodes().size)

    fail()
    assertErrorAboveStart()
  }

  private fun capture(mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    show()
    fail()
    assertErrorAboveStart()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun fail() {
    compose.runOnIdle { failed = true }
    compose.waitForIdle()
  }

  private fun assertErrorAboveStart() {
    compose.waitForIdle()
    val shown = compose.onNode(error).fetchSemanticsNode()
    assertWhole("the error", shown)
    assertWhole("Dismiss", compose.onNode(dismiss).fetchSemanticsNode())
    val action = compose.onNode(start).fetchSemanticsNode()
    assertWhole("Start", action)
    assertTrue("the error is not above Start", shown.boundsInRoot.bottom <= action.boundsInRoot.top)
  }

  private fun assertWhole(name: String, node: SemanticsNode) {
    val bounds = node.boundsInRoot
    assertEquals("$name is cut: $bounds", node.size.height.toFloat(), bounds.height, 1f)
    assertEquals("$name is cut: $bounds", node.size.width.toFloat(), bounds.width, 1f)
  }

  private fun block(index: Int) = compose.onNodeWithTag(PreviewActionTags.block(index))

  private val error
    get() = hasText(label(R.string.preview_confirm_error)) and placed

  private val dismiss
    get() = hasContentDescription(label(R.string.preview_dismiss_confirm_error)) and placed

  private val start
    get() = hasText(label(R.string.preview_start_workout)) and placed

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun show() {
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
        AppTheme(theme.value) {
          Surface {
            WorkoutPreviewScreen(
              content(failed),
              {},
              { started++ },
              { _, _ -> },
              {},
              {},
              { _, _ -> },
              field,
              {},
              {
                dismissed++
                failed = false
              },
            )
          }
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
        blocks = List(LAST_BLOCK + 1, ::suggestedBlock),
        feedback = "",
        reworking = false,
        reworkError = null,
        confirmError = failed,
      )

    fun suggestedBlock(index: Int) =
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
