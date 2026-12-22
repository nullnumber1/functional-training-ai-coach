package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())

  @Test fun fullPlanLight() = capture(ThemeMode.Light, content(), "workout_preview_full_light")

  @Test fun fullPlanDark() = capture(ThemeMode.Dark, content(), "workout_preview_full_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun ruLight() = capture(ThemeMode.Light, content(), "workout_preview_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun ruSuggestionLight() =
    capture(ThemeMode.Light, contentWithSuggestion(), "workout_preview_ru_suggestion_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun ruSuggestionLargeFontLight() {
    setContent(contentWithSuggestion())
    compose.onNodeWithText(label(R.string.preview_add_to_catalog)).performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_ru_suggestion_large_font_light.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large font keeps the action inside the screen`() {
    setContent(content())
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val actionNode = compose.onNodeWithText(label(R.string.preview_start_workout))
    val action = actionNode.fetchSemanticsNode().boundsInRoot
    assertTrue(action.left >= root.left && action.right <= root.right)
    assertTrue(action.top >= root.top && action.bottom <= root.bottom)
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      actionNode
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertEquals(true, laidOut)
    assertFits(results.single(), "action")
    val captionResults = mutableListOf<TextLayoutResult>()
    val captionLaidOut =
      compose
        .onNodeWithText(label(R.string.preview_coach_note), useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(captionResults)
    assertEquals(true, captionLaidOut)
    assertFits(captionResults.single(), "caption")
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_ru_large_font_light.png")
  }

  @Test
  fun reworkingLight() =
    capture(
      ThemeMode.Light,
      content().copy(feedback = "Less pressing", reworking = true),
      "workout_preview_reworking_light",
    )

  @Test
  fun errorLight() =
    capture(
      ThemeMode.Light,
      content().copy(feedback = "Less pressing", reworkError = ReworkErrorKind.Offline),
      "workout_preview_error_light",
    )

  @Test
  fun loadingLight() =
    capture(ThemeMode.Light, PreviewUiState.Loading, "workout_preview_loading_light")

  @Test
  fun notFoundLight() =
    capture(ThemeMode.Light, PreviewUiState.NotFound, "workout_preview_not_found_light")

  @Test
  fun notFoundDark() =
    capture(ThemeMode.Dark, PreviewUiState.NotFound, "workout_preview_not_found_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun lockedLargeFontLight() =
    capture(
      ThemeMode.Light,
      content(completed = setOf(2), locked = setOf(1)),
      "workout_preview_large_font_locked_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi")
  fun allFormatsLight() =
    capture(
      ThemeMode.Light,
      content(completed = setOf(2), locked = setOf(1)),
      "workout_preview_all_formats_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2600dp-xxhdpi")
  fun allFormatsDark() =
    capture(
      ThemeMode.Dark,
      content(completed = setOf(2), locked = setOf(1)),
      "workout_preview_all_formats_dark",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun allFormatsLargeFontLightTop() = largeFontCapture(ThemeMode.Light, "top", "light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun allFormatsLargeFontDarkTop() = largeFontCapture(ThemeMode.Dark, "top", "dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun allFormatsLargeFontLightBottom() = largeFontCapture(ThemeMode.Light, "bottom", "light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun allFormatsLargeFontDarkBottom() = largeFontCapture(ThemeMode.Dark, "bottom", "dark")

  private fun largeFontCapture(mode: ThemeMode, part: String, suffix: String) {
    setContent(content(completed = setOf(2), locked = setOf(1)), mode = mode)
    if (part == "bottom") compose.onNodeWithText("AMRAP").performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage(
        "src/test/screenshots/workout_preview_all_formats_large_font_${part}_$suffix.png",
      )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `localized row name and English caption wrap at double font size`() {
    val name = "Приседание со штангой на спине и длинным русским названием"
    val caption = "Barbell back squat with a very long English description"
    setContent(
      content(
        localizedNames = names + ("squat" to name),
        englishNames = mapOf("squat" to caption),
      ),
    )

    compose.onAllNodesWithText(name)[0].performScrollTo().assertIsDisplayed()
    compose.onAllNodesWithText(caption)[0].assertIsDisplayed()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_localized_large_font_light.png")
  }

  @Test
  fun `block heading speaks kind, format and state as one phrase`() {
    setContent(content(completed = setOf(2), locked = setOf(1)))

    // TalkBack uses the merged tree: a state description must not hide the kind and format.
    val current =
      compose
        .onNodeWithContentDescription(
          label(CoreUiR.string.block_header_state_up_next),
          substring = true,
        )
        .fetchSemanticsNode()
    val currentSpoken =
      current.config[SemanticsProperties.ContentDescription].orEmpty().joinToString(" ")
    assertTrue("Warm-up" in currentSpoken)
    assertTrue("Flow" in currentSpoken)
    assertTrue(label(CoreUiR.string.block_header_state_up_next) in currentSpoken)

    val locked =
      compose
        .onNodeWithContentDescription(
          label(CoreUiR.string.block_header_state_locked),
          substring = true,
        )
        .fetchSemanticsNode()
    val lockedSpoken =
      locked.config[SemanticsProperties.ContentDescription].orEmpty().joinToString(" ")
    assertTrue("Strength" in lockedSpoken)
    assertTrue("Sets" in lockedSpoken)

    compose.onAllNodesWithText("Intervals", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `a locked partially logged block is not highlighted as up next`() {
    setContent(content(completed = emptySet(), locked = setOf(0)))

    val current =
      compose
        .onAllNodesWithContentDescription(
          label(CoreUiR.string.block_header_state_up_next),
          substring = true,
        )
        .fetchSemanticsNodes()
    assertEquals(1, current.size)
    val spoken =
      current.single().config[SemanticsProperties.ContentDescription].orEmpty().joinToString(" ")
    assertTrue("Strength" in spoken)
  }

  @Test
  fun `a completed first block passes the highlight to the next one`() {
    setContent(content(completed = setOf(0), locked = emptySet()))

    val current =
      compose
        .onAllNodesWithContentDescription(
          label(CoreUiR.string.block_header_state_up_next),
          substring = true,
        )
        .fetchSemanticsNodes()
    assertEquals(1, current.size)
    val spoken =
      current.single().config[SemanticsProperties.ContentDescription].orEmpty().joinToString(" ")
    assertTrue("Strength" in spoken)
  }

  @Test
  fun scrolledTimerLight() {
    setContent(content(completed = setOf(2), locked = setOf(1)))
    compose.onAllNodesWithText("Burpee")[0].performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_scrolled_timer_light.png")
  }

  @Test
  fun feedbackBarLight() =
    captureFeedbackBar(
      DictationButtonState.Idle,
      "workout_preview_feedback_bar_light",
      ReworkErrorKind.NothingToRework,
    )

  @Test
  fun feedbackBarDictationIdle() =
    captureFeedbackBar(DictationButtonState.Idle, "workout_preview_feedback_bar_dictation_idle")

  @Test
  fun feedbackBarDictationRecording() =
    captureFeedbackBar(
      DictationButtonState.Recording,
      "workout_preview_feedback_bar_dictation_recording",
    )

  @Test
  fun feedbackBarDictationBusy() =
    captureFeedbackBar(DictationButtonState.Busy, "workout_preview_feedback_bar_dictation_busy")

  @Test
  fun `dictation button reports taps`() {
    var dictated = 0
    setFeedbackBar(onDictate = { dictated++ })

    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_start))
      .performClick()

    assertEquals(1, dictated)
  }

  @Test
  fun `dictation button stays labelled Dictate and inert during rework`() {
    var dictated = 0
    setFeedbackBar(reworking = true, onDictate = { dictated++ })

    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_start))
      .assertIsNotEnabled()
    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_busy))
      .assertDoesNotExist()

    assertEquals(0, dictated)
  }

  @Test
  fun `callbacks report block and item indices`() {
    val events = mutableListOf<String>()
    setContent(
      content(),
      onBack = { events += "back" },
      onStart = { events += "start" },
      onItemClick = { block, item -> events += "item:$block:$item" },
      onTimerClick = { block -> events += "timer:$block" },
      onAddItem = { block -> events += "add:$block" },
      onConfirmSuggestion = { block, item -> events += "suggestion:$block:$item" },
    )

    compose.onNodeWithText("Cat cow").performClick()
    compose
      .onAllNodes(hasText(label(R.string.preview_timer)) and hasClickAction())[0]
      .performScrollTo()
      .performClick()
    compose
      .onNodeWithContentDescription(label(R.string.preview_add_exercise_description, 2))
      .performScrollTo()
      .performClick()
    compose.onNodeWithText(label(R.string.preview_add_to_catalog)).performClick()
    compose.onNodeWithText(label(R.string.preview_start_workout)).performClick()
    compose.onNodeWithContentDescription(label(R.string.preview_back)).performClick()

    assertEquals(
      listOf(
        "item:0:0",
        "timer:2",
        "add:1",
        "suggestion:0:1",
        "start",
        "back",
      ),
      events,
    )
  }

  @Test
  fun `locked blocks show a lock, refuse edits and still open an exercise`() {
    val events = mutableListOf<String>()
    setContent(
      content(completed = setOf(2), locked = setOf(1)),
      onItemClick = { block, item -> events += "item:$block:$item" },
      onTimerClick = { block -> events += "timer:$block" },
      onAddItem = { block -> events += "add:$block" },
      onConfirmSuggestion = { block, item -> events += "suggestion:$block:$item" },
    )

    compose
      .onNodeWithContentDescription(
        label(CoreUiR.string.block_header_state_locked),
        substring = true,
      )
      .performScrollTo()
      .assertIsDisplayed()
    // The header scrolls in at the bottom edge, so its first row is still below the viewport.
    compose.onNodeWithText("Back squat").performScrollTo().performClick()
    assertEquals(
      5,
      compose
        .onAllNodes(hasText(label(R.string.preview_add_exercise)) and hasClickAction())
        .fetchSemanticsNodes()
        .size,
    )

    assertEquals(listOf("item:1:0"), events)
  }

  @Test
  fun `opening at a block puts its header at the top of the scroll area`() = assertBlockAtTop()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `opening at a block puts its header at the top at double font`() = assertBlockAtTop()

  private fun assertBlockAtTop() {
    setContent(content(), blockIndex = 2)
    compose.waitForIdle()

    val viewport = compose.onNodeWithTag(PreviewActionTags.SCROLL).fetchSemanticsNode().boundsInRoot
    val block =
      compose
        .onNodeWithTag(PreviewActionTags.block(2), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot

    assertTrue(
      abs(block.top - viewport.top) <= 1f,
      "Block starts at ${block.top} while the scroll area starts at ${viewport.top}",
    )
  }

  @Test
  fun `a restored preview keeps the owner's scroll position instead of the block`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      AppTheme {
        WorkoutPreviewScreen(
          content(),
          onBack = {},
          onStart = {},
          onItemClick = { _, _ -> },
          onTimerClick = {},
          onAddItem = {},
          onConfirmSuggestion = { _, _ -> },
          feedbackField = rememberTextFieldState(),
          onRework = {},
          onDismissConfirmError = {},
          timeSource = ElapsedTimeSource { 0L },
          blockIndex = 2,
        )
      }
    }
    compose.onNodeWithTag(PreviewActionTags.block(0), useUnmergedTree = true).performScrollTo()
    val before = blockTop(0)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, blockTop(0), 1f)
  }

  private fun blockTop(index: Int): Float =
    compose
      .onNodeWithTag(PreviewActionTags.block(index), useUnmergedTree = true)
      .fetchSemanticsNode()
      .positionInRoot
      .y

  @Test
  fun `an in progress preview continues the run and offers no plan changes`() {
    var started = 0
    setContent(content().copy(inProgress = true), onStart = { started++ })

    compose.onNodeWithText(label(R.string.preview_continue_workout)).performClick()

    assertEquals(1, started)
    compose.onNodeWithText(label(R.string.preview_start_workout)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.preview_rework)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.preview_feedback_label)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.preview_add_exercise)).assertDoesNotExist()
    assertEquals(
      0,
      compose
        .onAllNodes(hasText(label(R.string.preview_timer)) and hasClickAction())
        .fetchSemanticsNodes()
        .size,
    )
  }

  @Test
  fun `rework requires feedback`() {
    setContent(content())

    compose.onNodeWithText(label(R.string.preview_rework)).assertIsNotEnabled()
  }

  @Test
  fun `feedback field edits the text of its host`() {
    val field = TextFieldState()
    setContent(content(), feedbackField = field)

    compose.onNode(hasSetTextAction()).performTextInput("lighter")

    assertEquals("lighter", field.text.toString())
  }

  @Test
  fun `rework action is called when feedback is present`() {
    var reworked = 0
    setContent(content(feedback = "Less pressing"), onRework = { reworked++ })

    compose.onNodeWithText(label(R.string.preview_rework)).performClick()

    assertEquals(1, reworked)
  }

  @Test
  fun `reworking closes the field and replaces the action`() {
    setContent(content().copy(feedback = "Less pressing", reworking = true))

    compose.onNodeWithText(label(R.string.preview_feedback_label)).assertIsNotEnabled()
    compose.onNodeWithText(label(R.string.preview_rework)).assertDoesNotExist()
  }

  @Test
  fun `rework error is shown under the field`() {
    setContent(content().copy(reworkError = ReworkErrorKind.NothingToRework))

    compose.onNodeWithText(label(R.string.preview_error_nothing_to_rework)).assertIsDisplayed()
  }

  @Test
  fun `catalog refusal error is shown under the field`() {
    setContent(content().copy(reworkError = ReworkErrorKind.CatalogUnavailable))

    compose.onNodeWithText(label(R.string.preview_error_catalog_unavailable)).assertIsDisplayed()
  }

  @Test
  fun `confirmation error uses the preview error area and can be dismissed`() {
    var dismissed = 0
    setContent(
      content().copy(confirmError = true),
      onDismissConfirmError = { dismissed++ },
    )

    compose.onNodeWithText(label(R.string.preview_confirm_error)).assertIsDisplayed()
    compose
      .onNodeWithContentDescription(label(R.string.preview_dismiss_confirm_error))
      .performClick()
    assertEquals(1, dismissed)
  }

  private fun assertFits(layout: TextLayoutResult, label: String) {
    assertEquals(1, layout.lineCount, "$label wraps")
    assertTrue(
      layout.size.width <= layout.layoutInput.constraints.maxWidth,
      "$label is cut sideways",
    )
    assertTrue(
      layout.size.height <= layout.layoutInput.constraints.maxHeight,
      "$label is cut vertically",
    )
  }

  private fun capture(mode: ThemeMode, state: PreviewUiState, name: String) {
    setContent(state, mode = mode)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun captureFeedbackBar(
    state: DictationButtonState,
    name: String,
    error: ReworkErrorKind? = null,
  ) {
    setFeedbackBar(dictationButton = state, error = error)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertContrastGuardAcrossThemes(theme)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun setFeedbackBar(
    reworking: Boolean = false,
    dictationButton: DictationButtonState = DictationButtonState.Idle,
    error: ReworkErrorKind? = null,
    onDictate: () -> Unit = {},
    timeSource: TimeSource.WithComparableMarks = ElapsedTimeSource { 0L },
  ) {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          FeedbackBar(
            feedback = "Less pressing",
            reworking = reworking,
            error = error,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            onDictate = onDictate,
            dictationButton = dictationButton,
            timeSource = timeSource,
          )
        }
      }
    }
  }

  private fun setContent(
    state: PreviewUiState,
    mode: ThemeMode = ThemeMode.Light,
    onBack: () -> Unit = {},
    onStart: () -> Unit = {},
    onItemClick: (block: Int, item: Int) -> Unit = { _, _ -> },
    onTimerClick: (block: Int) -> Unit = {},
    onAddItem: (block: Int) -> Unit = {},
    onConfirmSuggestion: (block: Int, item: Int) -> Unit = { _, _ -> },
    feedbackField: TextFieldState =
      TextFieldState((state as? PreviewUiState.Content)?.feedback.orEmpty()),
    onRework: () -> Unit = {},
    onDismissConfirmError: () -> Unit = {},
    timeSource: TimeSource.WithComparableMarks = ElapsedTimeSource { 0L },
    blockIndex: Int? = null,
  ) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        WorkoutPreviewScreen(
          state,
          onBack,
          onStart,
          onItemClick,
          onTimerClick,
          onAddItem,
          onConfirmSuggestion,
          feedbackField,
          onRework,
          onDismissConfirmError,
          timeSource = timeSource,
          blockIndex = blockIndex,
        )
      }
    }
  }

  private fun content(
    feedback: String = "",
    completed: Set<Int> = emptySet(),
    locked: Set<Int> = emptySet(),
    localizedNames: Map<String, String> = names,
    englishNames: Map<String, String> = emptyMap(),
  ): PreviewUiState.Content {
    val blocks = PlanUiMapper.map(plan, localizedNames, completed, locked, englishNames)
    return PreviewUiState.Content(
      title = plan.title,
      rationale = plan.rationale,
      estimatedMinutes = plan.estimatedMinutes,
      blocks = blocks,
      feedback = feedback,
      reworking = false,
      reworkError = null,
    )
  }

  private fun contentWithSuggestion(): PreviewUiState.Content {
    val name = "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    val suggested =
      ItemUi(
        index = 0,
        name = name,
        item =
          Item(
            exerciseId = null,
            newExercise = NewExercise(name, MovementPattern.Mobility, emptyList(), "Описание"),
            sets = null,
            reps = null,
            timeSec = 30,
            distanceM = null,
            calories = null,
            load = null,
            restSec = null,
            note = null,
          ),
        suggestion = true,
      )
    return PreviewUiState.Content(
      title = "Силовая тренировка",
      rationale =
        "Сбалансируйте Push и Pull, добавьте короткий интервальный финишер и работайте в стабильном темпе",
      estimatedMinutes = 45,
      blocks =
        listOf(
          BlockUi(
            index = 0,
            kind = BlockKind.Mobility,
            format = BlockFormat.Flow,
            timer = TimerSpec(600, null, null, null, null, null),
            items = listOf(suggested),
            note = null,
            completed = false,
            locked = false,
          ),
        ),
      feedback = "Сделать меткон сложнее",
      reworking = false,
      reworkError = null,
    )
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}

private val names =
  mapOf(
    "cat_cow" to "Cat cow",
    "squat" to "Back squat",
    "burpee" to "Burpee",
    "stretch" to "Hip stretch",
  )

private val plan =
  WorkoutPlan(
    title = "Full body strength",
    rationale = "Push and pull in balance, with a short interval finisher.",
    estimatedMinutes = 45,
    blocks =
      listOf(
        Block(
          BlockKind.Warmup,
          BlockFormat.Flow,
          timer(durationSec = 600),
          listOf(item("cat_cow"), item(proposed = "Bird dog")),
          null,
        ),
        Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(item("squat", 5, 5)), null),
        Block(
          BlockKind.Metcon,
          BlockFormat.Intervals,
          timer(workSec = 90, restSec = 75, rounds = 4),
          listOf(item("burpee")),
          null,
        ),
        Block(BlockKind.Mobility, BlockFormat.Flow, timer(), listOf(item("stretch")), null),
        Block(
          BlockKind.Metcon,
          BlockFormat.Emom,
          timer(intervalSec = 60, rounds = 12),
          listOf(item("burpee")),
          null,
        ),
        Block(
          BlockKind.Metcon,
          BlockFormat.Amrap,
          timer(durationSec = 480),
          listOf(item("stretch")),
          null,
        ),
      ),
  )

private fun item(
  exerciseId: String? = null,
  sets: Int? = 3,
  reps: Int? = 8,
  proposed: String? = null,
) =
  Item(
    exerciseId = exerciseId,
    newExercise =
      proposed?.let { NewExercise(it, MovementPattern.Core, emptyList(), "Description") },
    sets = sets,
    reps = reps,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

private fun timer(
  durationSec: Int? = null,
  intervalSec: Int? = null,
  workSec: Int? = null,
  restSec: Int? = null,
  rounds: Int? = null,
) = TimerSpec(durationSec, null, intervalSec, workSec, restSec, rounds)
