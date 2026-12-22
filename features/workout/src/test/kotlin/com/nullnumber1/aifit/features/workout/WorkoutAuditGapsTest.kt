package com.nullnumber1.aifit.features.workout

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetContent
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.preview.FeedbackBar
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EDIT_ICON_TAG = "technique_edit_icon"
private const val LONG_RU_NAME =
  "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
private const val LONG_EN_NAME =
  "Lying prone stretch with the bent leg pulled towards the opposite shoulder"
private const val LONG_RU_STEP =
  "Встаньте прямо, ноги на ширине плеч и чуть согнуты в коленях, поясница слегка прогнута"
private const val LONG_EN_STEP =
  "Stand upright with the feet shoulder width apart and the knees slightly bent"

/** Node-bounds and alignment checks for the workout UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutAuditGapsTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  // The preview measures an unplaced copy of the pinned actions; only placed nodes are on screen.
  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  // Item 1: the Edit icon and its label keep the button's icon spacing.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 1 English normal font edit icon gap`() = checkEditIconGap()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 English double font edit icon gap`() = checkEditIconGap()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font edit icon gap`() = checkEditIconGap()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font edit icon gap`() = checkEditIconGap()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen edit icon gap`() = checkEditIconGap()

  // Item 2: the step number and the step text share their first baseline.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 2 English normal font step baseline`() = checkStepBaseline()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 English double font step baseline`() = checkStepBaseline()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font step baseline`() = checkStepBaseline()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font step baseline`() = checkStepBaseline()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen step baseline`() = checkStepBaseline()

  // Item 3: the catalog action sits below the name at both font sizes.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 3 English normal font suggestion action`() = checkSuggestionAction(normalFont = true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font suggestion action`() = checkSuggestionAction(normalFont = false)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font suggestion action`() = checkSuggestionAction(normalFont = true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font suggestion action`() = checkSuggestionAction(normalFont = false)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 narrow screen suggestion action`() = checkSuggestionAction(normalFont = false)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 3 English triple font start button grows`() = checkStartButtonGrows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2600dp-xxhdpi", fontScale = 3f)
  fun `item 3 Russian triple font start button grows`() = checkStartButtonGrows()

  // Item 4: loading dots follow the caption's last baseline when it wraps.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 4 English normal font dots on last baseline`() =
    checkDotsLastBaseline(late = false, wraps = false)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 English double font wide screen dots on last baseline`() =
    checkDotsLastBaseline(late = true, wraps = false)

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 4 English double font dots on last baseline`() =
    checkDotsLastBaseline(late = true, wraps = true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 4 Russian normal font dots on last baseline`() =
    checkDotsLastBaseline(late = false, wraps = false)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 Russian double font dots on last baseline`() =
    checkDotsLastBaseline(late = false, wraps = true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 4 narrow screen dots on last baseline`() =
    checkDotsLastBaseline(late = false, wraps = true)

  private fun checkEditIconGap() {
    setSheet()
    val icon = compose.onNodeWithTag(EDIT_ICON_TAG, useUnmergedTree = true).fetchSemanticsNode()
    val label = text(label(CoreUiR.string.technique_edit))
    assertGap(icon.boundsInRoot, label.boundsInRoot, "edit icon and label")
  }

  private fun checkStepBaseline() {
    val step = if (russian()) LONG_RU_STEP else LONG_EN_STEP
    setSheet(steps = listOf(step))
    val number = text("1")
    val body = text(step)
    val numberBaseline = number.boundsInRoot.top + layoutOf("1").getLineBaseline(0)
    val bodyBaseline = body.boundsInRoot.top + layoutOf(step).getLineBaseline(0)
    assertTrue(
      abs(numberBaseline - bodyBaseline) <= px(1.dp),
      "step number and text baselines differ by ${abs(numberBaseline - bodyBaseline)} px",
    )
  }

  private fun checkSuggestionAction(normalFont: Boolean) {
    val name = if (russian()) LONG_RU_NAME else LONG_EN_NAME
    setPreview(name)
    compose.onNodeWithText(name, useUnmergedTree = true).performScrollTo()
    val title = text(name)
    val addLabel = label(R.string.preview_add_to_catalog)
    val action =
      compose
        .onNode(
          hasText(addLabel) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
        )
        .performScrollTo()
        .fetchSemanticsNode()
    assertTrue(
      action.boundsInRoot.top >= title.boundsInRoot.bottom - 1f,
      "action must sit below the name: ${title.boundsInRoot}, ${action.boundsInRoot}",
    )
    assertGap(title.boundsInRoot, action.boundsInRoot, "suggestion name and action")
    assertTrue(
      action.boundsInRoot.height >= px(AppTheme.sizes.touchTarget) - 1f,
      "action is shorter than the touch target",
    )
    if (normalFont) {
      val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
      assertTrue(
        action.boundsInRoot.width <= screen.width / 2f + 1f,
        "action takes at least half the row: ${action.boundsInRoot}, $screen",
      )
    } else {
      assertWordsWhole(name)
    }
  }

  private fun checkStartButtonGrows() {
    setPreview(if (russian()) LONG_RU_NAME else LONG_EN_NAME)
    val start = label(R.string.preview_start_workout)
    val button =
      compose
        .onNode(
          hasText(start) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
            placed,
        )
        .fetchSemanticsNode()
    assertTrue(
      button.boundsInRoot.height > px(AppTheme.sizes.primaryAction),
      "start button does not grow with its glyphs: ${button.boundsInRoot.height} px",
    )
    val glyphs = text(start)
    assertTrue(
      glyphs.boundsInRoot.top >= button.boundsInRoot.top - 1f &&
        glyphs.boundsInRoot.bottom <= button.boundsInRoot.bottom + 1f,
      "start label is clipped by the button: ${button.boundsInRoot}, ${glyphs.boundsInRoot}",
    )
  }

  private fun checkDotsLastBaseline(late: Boolean, wraps: Boolean) {
    val source = ElapsedTimeSource { dispatcher.scheduler.currentTime * 1_000_000 }
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxWidth()) {
          FeedbackBar(
            feedback = "Make the metcon harder",
            reworking = true,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            timeSource = source,
          )
        }
      }
    }
    compose.waitForIdle()
    if (late) advance(11_000)
    // The English late caption and the Russian early caption are the ones long enough to wrap.
    val captionLabel = label(if (late) R.string.preview_rework_late else R.string.preview_reworking)
    val caption = text(captionLabel)
    val layout = layoutOf(captionLabel)
    if (wraps) assertTrue(layout.lineCount >= 2, "caption does not wrap: $captionLabel")
    val lastBaseline = caption.boundsInRoot.top + layout.getLineBaseline(layout.lineCount - 1)
    val dots = compose.onNodeWithTag(LoadingDotsTags.ROOT).fetchSemanticsNode()
    assertTrue(
      abs(dots.boundsInRoot.bottom - lastBaseline) <= px(1.dp),
      "dots are ${abs(dots.boundsInRoot.bottom - lastBaseline)} px away from the last baseline",
    )
  }

  private fun advance(millis: Long) {
    dispatcher.scheduler.advanceTimeBy(millis)
    dispatcher.scheduler.runCurrent()
    compose.waitForIdle()
  }

  private fun setSheet(steps: List<String> = listOf("Brace your core.")) {
    compose.setContent {
      AppTheme {
        Surface { TechniqueSheetContent("Приседания", emptyList(), steps, onEdit = {}) }
      }
    }
  }

  private fun setPreview(name: String) {
    val item =
      ItemUi(
        index = 0,
        name = name,
        item = Item(null, null, 3, 8, null, null, null, null, null, null),
        suggestion = true,
      )
    val state =
      PreviewUiState.Content(
        title = "Full body strength",
        rationale = "Push and pull in balance.",
        estimatedMinutes = 45,
        blocks =
          listOf(
            BlockUi(
              index = 0,
              kind = BlockKind.Warmup,
              format = BlockFormat.Flow,
              timer = TimerSpec(null, null, null, null, null, null),
              items = listOf(item),
              note = null,
              completed = false,
              locked = false,
            ),
          ),
        feedback = "",
        reworking = false,
        reworkError = null,
      )
    compose.setContent {
      AppTheme {
        WorkoutPreviewScreen(
          state,
          {},
          {},
          { _, _ -> },
          {},
          {},
          { _, _ -> },
          rememberTextFieldState(),
          {},
          {},
        )
      }
    }
  }

  private fun assertGap(first: Rect, second: Rect, name: String) {
    assertFalse(first.overlaps(second), "$name overlap: $first, $second")
    val horizontal =
      if (first.right <= second.left) second.left - first.right
      else if (second.right <= first.left) first.left - second.right else 0f
    val vertical =
      if (first.bottom <= second.top) second.top - first.bottom
      else if (second.bottom <= first.top) first.top - second.bottom else 0f
    assertTrue(
      max(horizontal, vertical) >= px(AppTheme.spacing.xs) - 1f,
      "$name gap ${max(horizontal, vertical)} is below ${AppTheme.spacing.xs}",
    )
  }

  private fun assertWordsWhole(value: String) {
    val result = layoutOf(value)
    for (line in 0 until result.lineCount) {
      val end = result.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == value.length || value[end].isWhitespace(),
        "$value breaks inside a word at $end",
      )
    }
  }

  private fun layoutOf(value: String): TextLayoutResult {
    val node =
      compose.onAllNodes(hasText(value) and placed, useUnmergedTree = true)[0].fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true,
      "no text layout for $value",
    )
    return results.single()
  }

  private fun text(value: String): SemanticsNode {
    val node =
      compose.onNode(hasText(value) and placed, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(node.boundsInRoot.height > 0f, "text '$value' is outside the viewport")
    return node
  }

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun russian(): Boolean = Locale.getDefault().language == "ru"

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
