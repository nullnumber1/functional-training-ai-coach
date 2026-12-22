package com.nullnumber1.aifit.features.summary

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Larger than any screen's scroll range: a scroll by it lands at the end. */
private const val MAX_SCROLL_PX = 100_000f

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  private val reviewNames =
    mapOf(
      "Barbell_Squat" to
        ExerciseText("Приседание со штангой", "Back squat", emptyList(), TextLanguage.RU),
    )

  @Test fun light() = capture(ThemeMode.Light, filled = false, "summary_light")

  @Test fun dark() = capture(ThemeMode.Dark, filled = false, "summary_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    renderFilledSummary()
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic state passed by this test, not app copy.
        text == "Morning strength" || text == "2" || text == "Warm-up" || text == "Strength"
      },
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `debrief question texts come from resources`() {
    val phase = question()
    renderDebrief(phase)
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic title, question and earlier turns passed by this test.
        text == "Morning strength" ||
          text == phase.text ||
          text in phase.turns.flatMap { listOf(it.question, it.answer) }
      },
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `debrief review texts come from resources`() {
    renderDebrief(review())
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic title, resolved catalog names and the entered weight passed by this test.
        text == "Morning strength" ||
          text in reviewNames.values.flatMap { listOf(it.nameLocal, it.nameEnglish) } ||
          text == "62.5"
      },
    )
  }

  @Test fun filledLight() = capture(ThemeMode.Light, filled = true, "summary_filled_light")

  @Test fun filledDark() = capture(ThemeMode.Dark, filled = true, "summary_filled_dark")

  @Test
  @Config(fontScale = 2f)
  fun filledLargeFontLight() =
    capture(ThemeMode.Light, filled = true, "summary_filled_large_font_light")

  @Test
  fun dictationIdle() =
    capture(ThemeMode.Light, filled = true, "summary_dictation_idle", DictationButtonState.Idle)

  @Test
  fun dictationRecording() =
    capture(
      ThemeMode.Light,
      filled = true,
      "summary_dictation_recording",
      DictationButtonState.Recording,
    )

  @Test
  fun dictationBusy() =
    capture(ThemeMode.Light, filled = true, "summary_dictation_busy", DictationButtonState.Busy)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = capture(ThemeMode.Light, filled = true, "summary_ru_font_1", ru = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontLight() {
    capture(ThemeMode.Light, filled = true, "summary_ru_font_2", ru = true)
    assertWithinScreen(label(R.string.summary_effort_label))
    // The note sits below the fold at double font; scroll it into view before measuring it.
    compose
      .onNodeWithText(label(R.string.summary_how_it_went), useUnmergedTree = true)
      .performScrollTo()
    assertWithinScreen(label(R.string.summary_how_it_went))
    assertWithinScreen(label(R.string.summary_save))
  }

  @Test
  @Config(fontScale = 2f)
  fun filledLargeFontDark() =
    capture(ThemeMode.Dark, filled = true, "summary_filled_large_font_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianDark() = capture(ThemeMode.Dark, filled = true, "summary_ru_font_1_dark", ru = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeFontDark() =
    capture(ThemeMode.Dark, filled = true, "summary_ru_font_2_dark", ru = true)

  @Test
  fun modelDownloadProgress() =
    capture(
      ThemeMode.Light,
      filled = true,
      "summary_model_download_progress",
      modelDownloadMb = 45 to 167,
    )

  @Test fun debriefQuestion() = captureDebrief(question(), "summary_debrief_question")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefQuestionRu() = captureDebrief(question(), "summary_debrief_question_ru", ru = true)

  @Test
  @Config(fontScale = 2f)
  fun debriefQuestionLargeFont() = captureDebrief(question(), "summary_debrief_question_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun debriefQuestionRuLargeFont() =
    captureDebrief(question(), "summary_debrief_question_ru_font_2", ru = true)

  @Test fun debriefReview() = captureDebrief(review(), "summary_debrief_review")

  @Test fun debriefReviewEdited() = captureDebrief(editedReview(), "summary_debrief_review_edited")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefReviewEditedRu() =
    captureDebrief(editedReview(), "summary_debrief_review_edited_ru", ru = true)

  @Test
  @Config(fontScale = 2f)
  fun debriefReviewEditedLargeFont() =
    captureDebrief(editedReview(), "summary_debrief_review_edited_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun debriefReviewEditedRuLargeFont() =
    captureDebrief(editedReview(), "summary_debrief_review_edited_ru_font_2", ru = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefReviewRu() = captureDebrief(review(), "summary_debrief_review_ru", ru = true)

  @Test
  @Config(fontScale = 2f)
  fun debriefReviewLargeFont() = captureDebrief(review(), "summary_debrief_review_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun debriefReviewRuLargeFont() =
    captureDebrief(review(), "summary_debrief_review_ru_font_2", ru = true)

  // The metcon time cap sits below the squat rows; these captures scroll it into view so the cap
  // cell itself is on the golden (#409).
  @Test
  fun debriefReviewCap() =
    captureDebrief(review(), "summary_debrief_review_cap", scrollTo = "12 min")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefReviewCapRu() =
    captureDebrief(review(), "summary_debrief_review_cap_ru", ru = true, scrollTo = "12 мин")

  @Test
  @Config(fontScale = 2f)
  fun debriefReviewCapLargeFont() =
    captureDebrief(review(), "summary_debrief_review_cap_font_2", scrollTo = "12 min")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun debriefReviewCapRuLargeFont() =
    captureDebrief(
      review(),
      "summary_debrief_review_cap_ru_font_2",
      ru = true,
      scrollTo = "12 мин",
    )

  @Test fun debriefError() = captureDebrief(error(), "summary_debrief_error")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefErrorRu() = captureDebrief(error(), "summary_debrief_error_ru", ru = true)

  @Test
  @Config(fontScale = 2f)
  fun debriefErrorLargeFont() = captureDebrief(error(), "summary_debrief_error_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun debriefErrorRuLargeFont() =
    captureDebrief(error(), "summary_debrief_error_ru_font_2", ru = true)

  @Test
  fun debriefQuestionDark() =
    captureDebrief(question(), "summary_debrief_question_dark", mode = ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefQuestionRuDark() =
    captureDebrief(question(), "summary_debrief_question_ru_dark", ru = true, mode = ThemeMode.Dark)

  @Test
  fun debriefReviewDark() =
    captureDebrief(review(), "summary_debrief_review_dark", mode = ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefReviewRuDark() =
    captureDebrief(review(), "summary_debrief_review_ru_dark", ru = true, mode = ThemeMode.Dark)

  @Test
  fun debriefErrorDark() =
    captureDebrief(error(), "summary_debrief_error_dark", mode = ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun debriefErrorRuDark() =
    captureDebrief(error(), "summary_debrief_error_ru_dark", ru = true, mode = ThemeMode.Dark)

  private fun question() =
    DebriefUiState.Question(
      "How many reps did you do on the squats?",
      listOf(DebriefTurn("How was the metcon?", "Five rounds.")),
      "",
      0,
    )

  private fun review() =
    DebriefUiState.Review(
      buildReviewRows(
        WorkoutPlan(
          "Voice session",
          "Synthetic rationale.",
          40,
          listOf(
            Block(
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                Item(
                  "Barbell_Squat",
                  null,
                  2,
                  8,
                  null,
                  null,
                  null,
                  Load(60.0, null, null),
                  null,
                  null,
                ),
              ),
              null,
            ),
            Block(
              BlockKind.Metcon,
              BlockFormat.Amrap,
              TimerSpec(720, null, null, null, null, null),
              emptyList(),
              null,
            ),
          ),
        ),
        DebriefFacts(setLogs = listOf(SetLog(0, 0, 0, 62.5, 6, null, true))),
        mapOf("Barbell_Squat" to "Back squat"),
      ),
    )

  /** The row after an edit: entered values are shown and nothing is marked "Not recorded". */
  private fun editedReview() =
    DebriefUiState.Review(
      listOf(
        ReviewRow(
          key = "s:0:0:0",
          title = ReviewTitle.Catalog("Barbell_Squat"),
          plan = ReviewValues(kg = 60.0, reps = 8),
          actual = ReviewValues(kg = 62.5, reps = 6, done = true),
          editableKg = true,
        ),
        ReviewRow(
          key = "s:0:0:1",
          title = ReviewTitle.Catalog("Barbell_Squat"),
          plan = ReviewValues(kg = 60.0, reps = 8),
          actual = ReviewValues(done = false),
        ),
      ),
    )

  private fun error() = DebriefUiState.Failed(AiFailureKind.Offline)

  private fun captureDebrief(
    phase: DebriefUiState,
    name: String,
    ru: Boolean = false,
    mode: ThemeMode = ThemeMode.Light,
    scrollTo: String? = null,
  ) {
    val callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          SummaryScreen(
            state =
              SummaryUiState(
                workoutTitle =
                  if (ru) label(R.string.summary_preview_workout) else "Morning strength",
                effort = 8,
                howItWent = if (ru) label(R.string.summary_preview_note) else "Felt strong.",
              ),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = phase,
            debriefCallbacks = callbacks,
            reviewNames = reviewNames,
          )
        }
      }
    }
    if (scrollTo != null) {
      // performScrollTo only brings the text to the viewport edge, under the save button's fade;
      // scroll the screen to its end, where the bottom padding lifts the last row above the button.
      compose.onNodeWithText(scrollTo, useUnmergedTree = true).performScrollTo()
      val screen = compose.onNode(hasScrollAction())
      screen.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
        check(scrollBy(0f, MAX_SCROLL_PX)) { "the summary did not scroll toward its end" }
      }
      compose.waitForIdle()
      compose.onNodeWithText(scrollTo, useUnmergedTree = true).assertIsDisplayed()
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun renderFilledSummary() {
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state =
              SummaryUiState(
                workoutTitle = "Morning strength",
                blocks =
                  listOf(
                    BlockSummary("Warm-up", BlockRating.Easy, BlockKind.Warmup),
                    BlockSummary("Strength", BlockRating.Hard, BlockKind.Strength),
                  ),
                effort = 8,
                howItWent = "Felt strong, squats were heavy.",
              ),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
          )
        }
      }
    }
  }

  private fun renderDebrief(phase: DebriefUiState) {
    val callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state =
              SummaryUiState(
                workoutTitle = "Morning strength",
                effort = 8,
                howItWent = "Felt strong.",
              ),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = phase,
            debriefCallbacks = callbacks,
            reviewNames = reviewNames,
          )
        }
      }
    }
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertWithinScreen(text: String) {
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    val bounds = node.boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$text is clipped horizontally: $bounds",
      bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
    )
    assertTrue(
      "$text is clipped vertically: $bounds",
      bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
    )
    val layouts = mutableListOf<TextLayoutResult>()
    assertEquals(
      true,
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts),
    )
    val layout = layouts.single()
    assertFalse("$text overflows its height", layout.didOverflowHeight)
    // A wrapped label needs its longest word to fit; a single line needs the whole phrase to fit.
    // hasVisualOverflow reports a false positive for text narrower than its layout constraint.
    assertFalse(
      "$text is clipped inside its ${layout.size} layout",
      layout.multiParagraph.intrinsics.minIntrinsicWidth > layout.size.width + 0.5f,
    )
  }

  private fun capture(
    mode: ThemeMode,
    filled: Boolean,
    name: String,
    dictationButton: DictationButtonState = DictationButtonState.Idle,
    modelDownloadMb: Pair<Int, Int>? = null,
    ru: Boolean = false,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          if (filled) {
            SummaryScreen(
              state =
                SummaryUiState(
                  workoutTitle =
                    if (ru) label(R.string.summary_preview_workout) else "Morning strength",
                  blocks =
                    listOf(
                      BlockSummary(
                        if (ru) label(R.string.summary_preview_block_warmup) else "Warm-up",
                        BlockRating.Easy,
                        BlockKind.Warmup,
                      ),
                      BlockSummary(
                        if (ru) label(R.string.summary_preview_block_strength) else "Strength",
                        BlockRating.Hard,
                        BlockKind.Strength,
                      ),
                    ),
                  effort = 8,
                  howItWent =
                    if (ru) label(R.string.summary_preview_note)
                    else "Felt strong, squats were heavy.",
                ),
              onEffort = {},
              onBlockRating = { _, _ -> },
              onHowItWent = {},
              onDictate = {},
              onSave = {},
              dictationButton = dictationButton,
              modelDownloadMb = modelDownloadMb,
            )
          } else {
            SummaryScreen()
          }
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
