package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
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
import com.nullnumber1.aifit.core.ui.R as CoreUiR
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

/**
 * The preview in a window lower than 480 dp (#693): nothing is pinned over the plan. The landscape
 * screenshots at font scale 2 use xhdpi, because at xxhdpi a file is larger than the 1 MiB limit of
 * the repository; the window has the same size in dp.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class WorkoutPreviewLowWindowTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var state by mutableStateOf(content())
  private var started = 0
  private var dismissed = 0

  // The pinned layout keeps a measured copy of its actions; only the placed node is on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test fun landscapeEnFont1() = checkLowWindow("landscape_en_font_1")

  @Test
  @Config(qualifiers = "en-w891dp-h411dp-land-xhdpi", fontScale = 2f)
  fun landscapeEnFont2() = checkLowWindow("landscape_en_font_2")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun landscapeRuFont1() = checkLowWindow("landscape_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xhdpi", fontScale = 2f)
  fun landscapeRuFont2() = checkLowWindow("landscape_ru_font_2")

  @Test
  @Config(qualifiers = "en-w411dp-h450dp-xxhdpi")
  fun splitScreenEnFont1() = checkLowWindow("split_en_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun splitScreenRuFont2() = checkLowWindow("split_ru_font_2")

  @Test
  fun scrolledStartActsOnce() {
    render()
    start().performScrollTo().performClick()
    assertEquals(1, started)
  }

  @Test fun failedReworkIsShownWithItsAction() = checkFailedRework()

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun failedReworkIsShownWithItsActionInRussianLandscapeAtFont2() = checkFailedRework()

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun failedReworkIsShownWithItsActionInRussianSplitScreenAtFont2() = checkFailedRework()

  @Test
  fun knownReworkErrorDoesNotScrollAgainAfterARestore() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Screen() }
    failRework()
    val header = compose.onNodeWithTag(PreviewActionTags.block(0)).performScrollTo()
    compose.waitForIdle()
    val before = header.fetchSemanticsNode().boundsInRoot

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, header.fetchSemanticsNode().boundsInRoot)
  }

  @Test fun failedConfirmationIsShownWithItsDismissal() = checkFailedConfirmation()

  @Test
  @Config(qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun failedConfirmationIsShownInRussianSplitScreenAtFont2() = checkFailedConfirmation()

  @Test
  fun restoredScreenKeepsTheScrollAndTheCollapsedTitle() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Screen() }
    compose.waitForIdle()
    start().performScrollTo()
    compose.waitForIdle()
    val before = start().fetchSemanticsNode().boundsInRoot

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, start().fetchSemanticsNode().boundsInRoot)
    assertTitleCollapsed()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun windowAtTheBreakpointKeepsTheActionsPinned() {
    render()
    compose.onNodeWithTag(PreviewActionTags.PINNED).assertExists()
  }

  private fun checkFailedRework() {
    render()
    failRework()
    assertShownWhole("feedback", compose.onNodeWithTag(PreviewActionTags.REWORK))
  }

  private fun failRework() {
    compose.runOnIdle {
      state = content().copy(feedback = "less jumping", reworkError = ReworkErrorKind.Offline)
    }
    compose.waitForIdle()
  }

  /** The plan stays at its start; the error is a line below it. */
  private fun checkFailedConfirmation() {
    render()
    compose.runOnIdle { state = content().copy(confirmError = true) }

    assertShownWhole(
      "error",
      compose.onNode(hasText(label(R.string.preview_confirm_error)) and placed),
    )
    val dismiss =
      compose.onNode(
        hasContentDescription(label(R.string.preview_dismiss_confirm_error)) and placed,
      )
    assertShownWhole("dismiss", dismiss)
    compose.assertScreenLayout()
    compose.assertContrastGuard()

    dismiss.performClick()
    assertEquals(1, dismissed)
  }

  private fun checkLowWindow(name: String) {
    render()
    compose.onNodeWithTag(PreviewActionTags.PINNED).assertDoesNotExist()
    assertTitleCollapsed()
    // At a large font the figures and the coach note fill the window; the block is a scroll away.
    val header =
      compose.onNode(
        hasText(label(CoreUiR.string.label_block_kind_strength)) and
          hasAnyAncestor(hasTestTag(PreviewActionTags.block(0))),
        useUnmergedTree = true,
      )
    if (compose.density.fontScale > 1f) header.performScrollTo()
    assertShownWhole("header of the first block", header)
    verify("workout_preview_low_$name")

    assertShownWhole(
      "feedback",
      compose.onNodeWithTag(PreviewActionTags.REWORK).performScrollTo(),
    )
    assertShownWhole("start", start().performScrollTo())
    verify("workout_preview_low_${name}_end")
  }

  private fun verify(name: String) {
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun assertTitleCollapsed() {
    val window = compose.onRoot().fetchSemanticsNode().size.height
    val title = tagged(PREVIEW_TITLE_EXPANDED).boundsInRoot
    assertTrue("the title takes ${title.height} of $window px", title.height <= 1f)
  }

  private fun assertShownWhole(name: String, node: SemanticsNodeInteraction) {
    compose.waitForIdle()
    val shown = node.fetchSemanticsNode()
    assertEquals(
      "$name is cut: ${shown.boundsInRoot}",
      shown.size.height.toFloat(),
      shown.boundsInRoot.height,
      1f,
    )
  }

  private fun render() {
    compose.setContent { Screen() }
    compose.waitForIdle()
  }

  @Composable
  private fun Screen() {
    AppTheme(theme.value) {
      Surface {
        WorkoutPreviewScreen(
          state,
          {},
          { started++ },
          { _, _ -> },
          {},
          {},
          { _, _ -> },
          rememberTextFieldState(state.feedback),
          {},
          { dismissed++ },
        )
      }
    }
  }

  private fun start(): SemanticsNodeInteraction =
    compose.onNode(hasText(label(R.string.preview_start_workout)) and placed)

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun tagged(tag: String): SemanticsNode =
    compose.onNode(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode()

  private companion object {
    const val FIRST_ITEM = "Back squat"

    fun content() =
      PreviewUiState.Content(
        title = "Squat, press and kettlebell swings",
        rationale = "Balanced movements in one session.",
        estimatedMinutes = 45,
        blocks = listOf(block(0, FIRST_ITEM), block(1, "Romanian deadlift")),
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
