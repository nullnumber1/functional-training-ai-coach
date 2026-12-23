package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.DoseField
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.LONG_RU_ERROR
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.PseudoLocaleAllow
import com.nullnumber1.aifit.features.history.assertTextWithinBounds
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.detailState
import com.nullnumber1.aifit.features.history.vm.historyZone
import com.nullnumber1.aifit.features.history.vm.toUiState
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val LONG_COACH_FEEDBACK =
  "Shoulder hurts when I press overhead, so swap the press for dumbbell rows " +
    "and keep the rest short today and finish light"
private const val COLLAPSED_LONG_TITLE =
  "Push, Row and Jump: Upper Horizontal Focus with a Long Mobility Finisher"
private const val DETAIL_FOOTER = "Heavy squats, finisher felt fast."
private const val RU_DETAIL_FOOTER = "Тяжёлые приседания, финиш прошёл быстро"
private val EN_FOLLOW_UP =
  listOf(
    FollowUpTurn(
      "How much weight was on the bar for the last set?",
      "Twenty kilograms, and the final set felt much heavier than the first two",
    ),
    FollowUpTurn("Did anything hurt?", "No, only some fatigue in the shoulders"),
  )
private val RU_FOLLOW_UP =
  listOf(
    FollowUpTurn(
      "Сколько веса было на грифе в последнем подходе?",
      "Двадцать килограммов, последний подход был тяжелее первых двух",
    ),
    FollowUpTurn("Что-то болело?", "Нет, только усталость в плечах"),
  )

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(sampleDetailContent, {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = PseudoLocaleAllow.historyDetail)
  }

  @Test fun completedLight() = capture(sampleDetailContent, ThemeMode.Light, "history_detail_light")

  @Test fun completedDark() = capture(sampleDetailContent, ThemeMode.Dark, "history_detail_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun followUpLight() = capture(followUpDetail(), ThemeMode.Light, "history_detail_follow_up_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun followUpDark() = capture(followUpDetail(), ThemeMode.Dark, "history_detail_follow_up_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun followUpRussianLight() =
    capture(followUpDetail(russian = true), ThemeMode.Light, "history_detail_follow_up_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun followUpRussianDoubleFontLight() =
    capture(
      followUpDetail(russian = true),
      ThemeMode.Light,
      "history_detail_follow_up_ru_double_font_light",
    )

  @Test
  fun pendingDebriefLight() =
    capture(pendingDetail(), ThemeMode.Light, "history_detail_pending_light")

  @Test
  fun pendingDebriefDark() = capture(pendingDetail(), ThemeMode.Dark, "history_detail_pending_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun pendingDebriefRussianDark() =
    capture(pendingDetail(russian = true), ThemeMode.Dark, "history_detail_pending_ru_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun pendingDebriefDoubleFontLight() =
    capture(pendingDetail(), ThemeMode.Light, "history_detail_pending_double_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun pendingDebriefRussianLight() =
    capture(pendingDetail(russian = true), ThemeMode.Light, "history_detail_pending_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun pendingDebriefRussianDoubleFontLight() =
    capture(
      pendingDetail(russian = true),
      ThemeMode.Light,
      "history_detail_pending_ru_double_font_light",
    )

  /** A stored plan resolved through the shared text rule, including its proposed exercise. */
  private fun localizedDetail(language: TextLanguage): HistoryDetailUiState {
    val exercise =
      Exercise(
        ExerciseId("squat"),
        "Back squat",
        MovementPattern.Squat,
        listOf(Equipment.Barbell),
      )
    val text =
      if (language == TextLanguage.RU) {
        ExerciseText("Приседание со штангой", "Back squat", emptyList(), TextLanguage.RU)
      } else {
        ExerciseText("", "Back squat", emptyList(), TextLanguage.EN)
      }
    val (names, englishNames) = localizedNames(listOf(exercise), mapOf("squat" to text))
    return detailState(completedWorkout, names, historyZone, englishNames = englishNames)
      .toUiState(errorText = "Synthetic error text")
  }

  private fun pendingDetail(russian: Boolean = false) =
    sampleDetailContent.copy(
      debriefPending = true,
      howItWent = if (russian) "Тяжёлые приседания, финиш прошёл быстро" else DETAIL_FOOTER,
    )

  /** The feedback island alone: the note plus two follow-up turns, one long enough to wrap. */
  private fun followUpDetail(russian: Boolean = false): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      title = if (russian) "Силовая тренировка" else sampleDetailContent.title,
      rationale =
        if (russian) "Толчок и тяга в балансе с коротким финишем"
        else sampleDetailContent.rationale,
      checkin = null,
      blocks = emptyList(),
      edits = emptyList(),
      effort = 7,
      howItWent = if (russian) RU_DETAIL_FOOTER else DETAIL_FOOTER,
      followUp = if (russian) RU_FOLLOW_UP else EN_FOLLOW_UP,
      place = if (russian) PlaceLabel.Named("Дом") else sampleDetailContent.place,
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun localizedNamesRussianLight() =
    capture(localizedDetail(TextLanguage.RU), ThemeMode.Light, "history_detail_localized_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun localizedNamesEnglishLight() =
    capture(localizedDetail(TextLanguage.EN), ThemeMode.Light, "history_detail_localized_en_light")

  @Test fun runLight() = capture(runDetailContent(), ThemeMode.Light, "history_detail_run_light")

  @Test fun runDark() = capture(runDetailContent(), ThemeMode.Dark, "history_detail_run_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun runRussianDoubleFontLight() =
    capture(runDetailContent(), ThemeMode.Light, "history_detail_run_ru_double_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun twoSetsLight() = capture(twoSetsDetail(), ThemeMode.Light, "history_detail_two_sets_light")

  @Test
  fun deleteDialogLight() =
    capture(
      sampleDetailContent.copy(deleteConfirmation = true),
      ThemeMode.Light,
      "history_detail_delete_dialog_light",
    )

  @Test
  fun deleteDialogDark() =
    capture(
      sampleDetailContent.copy(deleteConfirmation = true),
      ThemeMode.Dark,
      "history_detail_delete_dialog_dark",
    )

  @Test
  fun deleteErrorLight() =
    capture(
      sampleDetailContent.copy(deleteConfirmation = true, deleteError = true),
      ThemeMode.Light,
      "history_detail_delete_error_light",
    )

  @Test
  fun cancelledLight() =
    capture(cancelledDetailContent(), ThemeMode.Light, "history_detail_cancelled_light")

  @Test
  fun loadingLight() =
    capture(HistoryDetailUiState.Loading, ThemeMode.Light, "history_detail_loading_light")

  @Test
  fun notFoundLight() =
    capture(HistoryDetailUiState.NotFound, ThemeMode.Light, "history_detail_not_found_light")

  @Test
  fun notFoundDark() =
    capture(HistoryDetailUiState.NotFound, ThemeMode.Dark, "history_detail_not_found_dark")

  @Test
  fun errorLight() =
    capture(
      HistoryDetailUiState.Error("Check your connection and try again."),
      ThemeMode.Light,
      "history_detail_error_light",
    )

  @Test
  fun errorDark() =
    capture(
      HistoryDetailUiState.Error("Check your connection and try again."),
      ThemeMode.Dark,
      "history_detail_error_dark",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun longContentLight() =
    capture(sampleDetailContent, ThemeMode.Light, "history_detail_long_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun longContentDoubleFontLight() =
    capture(sampleDetailContent, ThemeMode.Light, "history_detail_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun editsLongNamesDoubleFontLight() =
    capture(longEditsDetail(), ThemeMode.Light, "history_detail_edits_long_font_light")

  /** Narrow window, Russian, double font: every tappable name wraps in full and between words. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h1800dp-xxhdpi", fontScale = 2f)
  fun editsRussianNarrowDoubleFontLight() {
    captureRussianLong(
      russianEditsDetail(),
      ThemeMode.Light,
      "history_detail_edits_ru_narrow_font_light",
    )
    assertEditNamesStayWhole(expected = 6)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "history_detail_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() =
    captureRussian(ThemeMode.Light, "history_detail_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun russianLongLight() =
    captureRussianLong(
      russianLongDetail(),
      ThemeMode.Light,
      "history_detail_ru_long_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun russianLongDoubleFontLight() =
    captureRussianLong(
      russianLongDetail(),
      ThemeMode.Light,
      "history_detail_ru_long_large_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
  fun collapsedLongEnglishTitleLight() {
    captureCollapsed(
      sampleDetailContent.copy(title = COLLAPSED_LONG_TITLE),
      DETAIL_FOOTER,
      ThemeMode.Light,
      "history_detail_collapsed_long_en_light",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun collapsedLongRussianTitleLight() {
    captureCollapsed(
      russianLongDetail(),
      RU_DETAIL_FOOTER,
      ThemeMode.Light,
      "history_detail_collapsed_long_ru_light",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun collapsedLongEnglishTitleDoubleFontLight() {
    captureCollapsed(
      sampleDetailContent.copy(title = COLLAPSED_LONG_TITLE),
      DETAIL_FOOTER,
      ThemeMode.Light,
      "history_detail_collapsed_long_en_double_font_light",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun collapsedLongRussianTitleDoubleFontLight() {
    captureCollapsed(
      russianLongDetail(),
      RU_DETAIL_FOOTER,
      ThemeMode.Light,
      "history_detail_collapsed_long_ru_double_font_light",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLongErrorLight() =
    captureRussianLong(
      HistoryDetailUiState.Error(LONG_RU_ERROR),
      ThemeMode.Light,
      "history_detail_ru_long_error_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLongErrorDoubleFontLight() =
    captureRussianLong(
      HistoryDetailUiState.Error(LONG_RU_ERROR),
      ThemeMode.Light,
      "history_detail_ru_long_error_large_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun coachFeedbackDoubleFontLight() {
    capture(
      longFeedbackDetail(),
      ThemeMode.Light,
      "history_detail_edits_coach_feedback_font_light",
    )

    val timeLayouts = mutableListOf<TextLayoutResult>()
    val time = compose.onNodeWithText("09:12").fetchSemanticsNode()
    assertEquals(
      true,
      time.config[SemanticsActions.GetTextLayoutResult].action?.invoke(timeLayouts),
    )
    assertEquals(1, timeLayouts.single().lineCount)
    val feedbackLayouts = mutableListOf<TextLayoutResult>()
    val feedback = compose.onNodeWithText(LONG_COACH_FEEDBACK).fetchSemanticsNode()
    assertEquals(
      true,
      feedback.config[SemanticsActions.GetTextLayoutResult].action?.invoke(feedbackLayouts),
    )
    assertTrue(feedbackLayouts.single().lineCount > 1)
    assertWordsStayWhole("Overhead press")
  }

  /** Each edit-log name button wraps only between words; none is cut to a line count. */
  private fun assertEditNamesStayWhole(expected: Int) {
    val names =
      compose
        .onAllNodes(
          SemanticsMatcher("edit name") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(HISTORY_EDIT_NAME_TAG) ==
              true
          },
        )
        .fetchSemanticsNodes()
    assertEquals(expected, names.size)
    names.forEach { node ->
      val layouts = mutableListOf<TextLayoutResult>()
      assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
      val layout = layouts.single()
      val text = layout.layoutInput.text.text
      assertTrue(!layout.hasVisualOverflow, "$text is cut")
      for (line in 0 until layout.lineCount) {
        val end = layout.getLineEnd(line, visibleEnd = true)
        assertTrue(
          end == text.length || text[end] == ' ' || text[end - 1] == '-',
          "$text breaks inside a word at $end",
        )
      }
    }
  }

  /** A wrapped name must break only between words, never inside one. */
  private fun assertWordsStayWhole(text: String) {
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithText(text).fetchSemanticsNode()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
    val layout = layouts.single()
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(end == text.length || text[end] == ' ', "$text breaks inside a word at $end")
    }
  }

  /** A coach edit with a long feedback at double font: the label and clock must both stay whole. */
  private fun longFeedbackDetail(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      checkin = null,
      blocks = emptyList(),
      edits =
        listOf(
          EditUi(
            LocalDateTime.of(2026, 12, 28, 9, 12),
            EditSource.AiFeedback,
            LONG_COACH_FEEDBACK,
            listOf(EditChangeUi.ItemRemoved("Overhead press")),
          ),
        ),
      effort = null,
      howItWent = null,
    )

  /** The edits island alone at double font: long names must wrap and keep the arrow visible. */
  private fun longEditsDetail(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      checkin = null,
      blocks = emptyList(),
      edits =
        listOf(
          EditUi(
            LocalDateTime.of(2026, 12, 28, 9, 12),
            EditSource.Manual,
            null,
            listOf(
              EditChangeUi.ExerciseSwapped("Romanian deadlift", "Single-leg Romanian deadlift"),
              EditChangeUi.DoseChanged("Single-leg Romanian deadlift", DoseField.Reps, 5, 3),
            ),
          ),
        ),
      effort = null,
      howItWent = null,
    )

  /** Every kind of edit-log name in Russian, with the longest names, plus a block row. */
  private fun russianEditsDetail(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      title = "Сила",
      checkin = null,
      blocks = emptyList(),
      edits =
        listOf(
          EditUi(
            LocalDateTime.of(2026, 12, 28, 9, 12),
            EditSource.AiFeedback,
            "Болит плечо",
            listOf(
              EditChangeUi.ExerciseSwapped(
                "Румынская становая тяга",
                "Румынская становая тяга на одной ноге с гантелями",
              ),
              EditChangeUi.DoseChanged(
                "Румынская становая тяга на одной ноге с гантелями",
                DoseField.Reps,
                5,
                3,
              ),
              EditChangeUi.ItemAdded("Отжимание от пола с узкой постановкой рук"),
              EditChangeUi.ItemRemoved("Жим штанги стоя над головой"),
              EditChangeUi.ItemChanged("Приседание со штангой в глубоком седе"),
              EditChangeUi.BlockAdded(
                BlockSheetTarget(BlockKind.Mobility, BlockFormat.Sets, emptyList()),
              ),
            ),
          ),
        ),
      effort = null,
      howItWent = null,
      place = PlaceLabel.Named("Дом"),
    )

  /** Two completed sets with different doses: weight, reps and a whole-minute duration. */
  private fun twoSetsDetail(): HistoryDetailUiState.Content {
    val strength = sampleDetailContent.blocks.first()
    return sampleDetailContent.copy(
      blocks =
        listOf(
          strength.copy(
            items =
              listOf(
                strength.items
                  .first()
                  .copy(
                    sets = listOf(SetFact(60.0, 5, null), SetFact(62.5, 4, 240)),
                  ),
              ),
          ),
        ),
    )
  }

  /** Real Russian chrome and data, with the longest names and feedback. */
  private fun russianLongDetail(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      title = LONG_RU_TITLE,
      rationale =
        "Толчок и тяга в балансе с коротким интервальным финишем перед растяжкой и дыханием",
      checkin = CheckinUi(60, 3, listOf(BodyArea.Shoulders), "Штанговая стойка была занята"),
      blocks =
        sampleDetailContent.blocks.map { block ->
          block.copy(
            items =
              block.items.map { item ->
                item.copy(
                  name =
                    when (item.name) {
                      "Back squat" -> "Приседание со штангой в глубоком седе"
                      "Push-up" -> "Отжимание от пола с узкой постановкой рук"
                      else -> "Берпи с прыжком вверх"
                    },
                )
              },
          )
        },
      edits =
        listOf(
          EditUi(
            LocalDateTime.of(2026, 12, 28, 9, 12),
            EditSource.AiFeedback,
            "Болит плечо при жиме над головой, заменить на тягу гантелей",
            listOf(
              EditChangeUi.ExerciseSwapped("Жим лёжа", "Тяга гантелей"),
              EditChangeUi.DoseChanged("Тяга гантелей", DoseField.Reps, 5, 3),
            ),
          ),
        ),
      howItWent = "Тяжёлые приседания, финиш прошёл быстро",
      place = PlaceLabel.Named("Дом"),
    )

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(sampleDetailContent, mode, name)
    assertTextWithinBounds(compose)
  }

  private fun captureRussianLong(state: HistoryDetailUiState, mode: ThemeMode, name: String) {
    capture(state, mode, name)
    assertTextWithinBounds(compose)
  }

  private fun capture(state: HistoryDetailUiState, mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { HistoryDetailScreen(state, {}) } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  /** Scrolls past the expanded title, then captures the pinned two-line header. */
  private fun captureCollapsed(
    state: HistoryDetailUiState,
    footer: String,
    mode: ThemeMode,
    name: String,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { HistoryDetailScreen(state, {}) } } }
    compose.waitForIdle()
    compose.onNodeWithText(footer).performScrollTo()
    compose.waitForIdle()
    compose.onNodeWithTag(DETAIL_TITLE_COLLAPSED).assertExists()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
