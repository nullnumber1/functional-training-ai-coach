package com.nullnumber1.aifit.features.workout.acceptance

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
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
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PREVIEW_LAND = "w891dp-h411dp-land-xxhdpi"
private const val PREVIEW_SPLIT = "w411dp-h450dp-xxhdpi"
private const val PREVIEW_CHANGE = "Shorter, please"

/** Acceptance tests of #693: the workout preview in a window lower than 480 dp. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$PREVIEW_LAND")
class LowWindowPreviewAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val field = TextFieldState(PREVIEW_CHANGE)
  private var state by mutableStateOf(content(null))

  /** The preview also measures a copy of its actions that is never placed. */
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test
  fun `the first block is visible without scrolling in landscape`() = assertFirstBlockVisible()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_LAND")
  fun `the first block is visible without scrolling in Russian landscape`() =
    assertFirstBlockVisible()

  @Test
  @Config(qualifiers = "en-$PREVIEW_SPLIT")
  fun `the first block is visible without scrolling in a short window`() = assertFirstBlockVisible()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_SPLIT")
  fun `the first block is visible without scrolling in a short Russian window`() =
    assertFirstBlockVisible()

  @Test
  @Config(fontScale = 2f)
  fun `the first block is reached without pinned actions in landscape at double font`() =
    assertFirstBlockReached()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_LAND", fontScale = 2f)
  fun `the first block is reached without pinned actions in Russian landscape at double font`() =
    assertFirstBlockReached()

  @Test
  @Config(qualifiers = "en-$PREVIEW_SPLIT", fontScale = 2f)
  fun `the first block is reached without pinned actions in a short window at double font`() =
    assertFirstBlockReached()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_SPLIT", fontScale = 2f)
  fun `the first block is reached without pinned actions in a short Russian window at double`() =
    assertFirstBlockReached()

  @Test fun `the feedback field and Start end the plan in landscape`() = assertActionsEndThePlan()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_LAND", fontScale = 2f)
  fun `the feedback field and Start end the plan in Russian landscape at double font`() =
    assertActionsEndThePlan()

  @Test
  @Config(qualifiers = "ru-$PREVIEW_SPLIT")
  fun `the feedback field and Start end the plan in a short Russian window`() =
    assertActionsEndThePlan()

  @Test
  @Config(qualifiers = "en-$PREVIEW_SPLIT", fontScale = 2f)
  fun `the feedback field and Start end the plan in a short window at double font`() =
    assertActionsEndThePlan()

  @Test
  @Config(qualifiers = "en-w891dp-h891dp-xxhdpi")
  fun `the typed change survives two rotations`() {
    var window by mutableStateOf(DpSize(411.dp, 891.dp))
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(window)) {
        AppTheme {
          Surface {
            WorkoutPreviewScreen(
              state,
              {},
              {},
              { _, _ -> },
              {},
              {},
              { _, _ -> },
              field,
              {},
              {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
    header(2).performScrollTo()

    compose.runOnIdle { window = DpSize(891.dp, 411.dp) }
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertChangeKept()
    assertStartScrolls()

    compose.runOnIdle { window = DpSize(411.dp, 891.dp) }
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertChangeKept()
    header(0).performScrollTo()
    start().assertIsDisplayed()
  }

  @Test
  fun `the error of a failed rework is visible with its action in landscape`() {
    open(onRework = { state = content(ReworkErrorKind.Offline) })
    assertStartScrolls()

    rework().performClick()
    compose.waitForIdle()

    val error =
      compose.onNode(hasText(label(R.string.preview_error_offline)) and placed).assertIsDisplayed()
    assertWhole(error, "the error")
    assertWhole(rework(), "Rework")
    assertChangeKept()
  }

  @Test
  fun `two taps on the scrolled Start open one run`() {
    val viewModel = PreviewVmFixtures.viewModel()
    val opened = mutableListOf<String>()
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(viewModel, {}, { opened += it }) } }
    }
    compose.waitForIdle()
    assertStartScrolls()
    val tap = checkNotNull(start().fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()

    assertEquals(listOf(PreviewVmFixtures.record.id), opened)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun `the actions stay pinned in a window of 480 dp`() = assertActionsPinned()

  @Test
  @Config(qualifiers = "en-w891dp-h480dp-land-xxhdpi")
  fun `the actions stay pinned in a wide window of 480 dp`() = assertActionsPinned()

  private fun assertFirstBlockVisible() {
    open()

    assertWhole(header(0), "the header of the first block")
    compose.assertScreenLayout()
  }

  /** The note of the coach alone may fill a low window at this font, so the plan is scrolled. */
  private fun assertFirstBlockReached() {
    open()

    header(0).performScrollTo()
    compose.waitForIdle()

    assertWhole(header(0), "the header of the first block")
    start().assertIsNotDisplayed()
    change().assertIsNotDisplayed()
    compose.assertScreenLayout()
  }

  private fun assertActionsEndThePlan() {
    open()
    assertStartScrolls()

    change().performScrollTo()
    compose.waitForIdle()
    assertWhole(change(), "the feedback field")
    val lastBlock = bottom(compose.onNode(hasTestTag(PreviewActionTags.block(3))))
    assertTrue(lastBlock <= top(change()), "the feedback field is not below the plan")
    assertTrue(bottom(change()) <= top(start()), "Start is not below the feedback field")
    compose.assertScreenLayout()
  }

  /** Start is off the screen at the beginning of the plan, and scrolling brings it. */
  private fun assertStartScrolls() {
    header(0).performScrollTo()
    compose.waitForIdle()
    start().assertIsNotDisplayed()
    start().performScrollTo()
    compose.waitForIdle()
    assertWhole(start(), "Start")
  }

  private fun assertActionsPinned() {
    open()
    val before = listOf(start(), change()).map { it.assertIsDisplayed().bounds() }

    header(3).performScrollTo()
    compose.waitForIdle()

    assertEquals(before, listOf(start(), change()).map { it.assertIsDisplayed().bounds() })
  }

  private fun assertChangeKept() =
    assertEquals(
      PREVIEW_CHANGE,
      change().fetchSemanticsNode().config[SemanticsProperties.EditableText].text,
    )

  private fun assertWhole(interaction: SemanticsNodeInteraction, what: String) {
    val node: SemanticsNode = interaction.fetchSemanticsNode()
    val bounds = node.boundsInRoot
    val window = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().boundsInRoot
    assertTrue(
      bounds.height >= node.size.height - 1f && bounds.width >= node.size.width - 1f,
      "$what is cut: $bounds of ${node.size}",
    )
    assertTrue(bounds.bottom <= window.bottom, "$what is below the window: $bounds")
  }

  private fun header(block: Int): SemanticsNodeInteraction =
    compose.onNode(isHeading() and hasAnyAncestor(hasTestTag(PreviewActionTags.block(block))))

  private fun change(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction() and placed)

  private fun rework(): SemanticsNodeInteraction = button(R.string.preview_rework)

  private fun start(): SemanticsNodeInteraction = button(R.string.preview_start_workout)

  private fun button(id: Int): SemanticsNodeInteraction =
    compose.onNode(hasText(label(id)) and hasClickAction() and placed)

  private fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInRoot

  private fun top(interaction: SemanticsNodeInteraction): Float =
    interaction.fetchSemanticsNode().positionInRoot.y

  private fun bottom(interaction: SemanticsNodeInteraction): Float =
    interaction.fetchSemanticsNode().let { it.positionInRoot.y + it.size.height }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun open(onRework: () -> Unit = {}) {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            state,
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            field,
            onRework,
            {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    fun content(error: ReworkErrorKind?) =
      PreviewUiState.Content(
        title = "Full body",
        rationale = "Push and pull in balance.",
        estimatedMinutes = 45,
        blocks = List(4, ::block),
        feedback = PREVIEW_CHANGE,
        reworking = false,
        reworkError = error,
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
              "Squat $index",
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
