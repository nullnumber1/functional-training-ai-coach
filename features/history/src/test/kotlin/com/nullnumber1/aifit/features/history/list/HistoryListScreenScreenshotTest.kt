package com.nullnumber1.aifit.features.history.list

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.PseudoLocaleAllow
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.assertTextWithinBounds
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val AUDIT_PLACE = "Outdoors"
private const val AUDIT_SQUAT = "Присед, жим стоя и махи гирей"
private const val AUDIT_FATIGUE = "Становая и жим: сила на усталость 3/5"
private const val AUDIT_HINGE = "Hinge, Press and Row-Squat Burner"
private const val AUDIT_FULL_BODY = "Full-Body Strength: Deadlift, Press and Squat Engine"

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryListScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `squat press and kettlebell title at font 1 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_SQUAT)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `deadlift press and fatigue title at font 1 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_FATIGUE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `hinge press and row title at font 1 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_HINGE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `full body engine title at font 1 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_FULL_BODY)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `squat press and kettlebell title at font 2 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_SQUAT)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `deadlift press and fatigue title at font 2 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_FATIGUE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `hinge press and row title at font 2 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_HINGE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `full body engine title at font 2 keeps badge below place`() =
    checkBadgeBelowPlace(AUDIT_FULL_BODY)

  @Test
  fun `short English title keeps the badge below the place line`() = checkBadgeBelowPlace("Leg Day")

  /** The badge shares the title's start edge and sits under the place in every single row. */
  private fun checkBadgeBelowPlace(title: String) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState =
            HistoryListUiState.Content(
              listOf(
                HistoryRowUi(
                  id = "audit",
                  date = LocalDate.of(2026, 12, 28),
                  title = title,
                  durationMinutes = 58,
                  blockKinds = listOf(BlockKind.Strength),
                  effort = 7,
                  status = WorkoutStatus.Cancelled,
                  place = PlaceLabel.Named(AUDIT_PLACE),
                ),
              ),
            ),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    compose.waitForIdle()
    // The row shows the title with break opportunities after its hyphens (#525).
    val name =
      compose
        .onNodeWithText(title.breakableAfterHyphens(), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val place =
      compose.onNodeWithText(AUDIT_PLACE, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val badge =
      compose
        .onNodeWithTag(HISTORY_STATUS_BADGE_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "$title: badge starts at ${badge.left}, title at ${name.left}",
      abs(badge.left - name.left) <= tolerance,
    )
    assertTrue(
      "$title: badge top ${badge.top} is not below place bottom ${place.bottom}",
      badge.top >= place.bottom,
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent {
      AppTheme {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = HistoryListUiState.Content(sampleHistoryRows),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = PseudoLocaleAllow.historyList)
  }

  @Test
  fun twoMonthsLight() =
    capture(HistoryListUiState.Content(sampleHistoryRows), ThemeMode.Light, "history_list_light")

  @Test
  fun twoMonthsDark() =
    capture(HistoryListUiState.Content(sampleHistoryRows), ThemeMode.Dark, "history_list_dark")

  @Test
  fun emptyLight() = capture(HistoryListUiState.Empty, ThemeMode.Light, "history_list_empty_light")

  @Test
  fun emptyDark() = capture(HistoryListUiState.Empty, ThemeMode.Dark, "history_list_empty_dark")

  @Test
  fun loadingLight() =
    capture(HistoryListUiState.Loading, ThemeMode.Light, "history_list_loading_light")

  @Test
  fun loadingDark() =
    capture(HistoryListUiState.Loading, ThemeMode.Dark, "history_list_loading_dark")

  @Test
  fun errorLight() = capture(HistoryListUiState.Error, ThemeMode.Light, "history_list_error_light")

  @Test
  fun errorDark() = capture(HistoryListUiState.Error, ThemeMode.Dark, "history_list_error_dark")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "history_list_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianDefaultPlace() {
    capture(
      HistoryListUiState.Content(listOf(sampleHistoryRows.first())),
      ThemeMode.Light,
      "history_list_ru_default_place",
    )
    compose.onNodeWithText("Зал", useUnmergedTree = true).assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() = captureRussian(ThemeMode.Light, "history_list_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `month title starts at the first card edge`() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = HistoryListUiState.Content(sampleHistoryRows),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    val month =
      AppDateFormatter(Locale.forLanguageTag("ru"))
        .monthYear(YearMonth.from(sampleHistoryRows.first().date))
    val title =
      compose.onNode(hasText(month), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val card = compose.onAllNodesWithTag(HISTORY_ROW_TAG)[0].fetchSemanticsNode().boundsInRoot
    assertSameStartEdge("Month title", title, card)
  }

  @Test
  fun pendingDebriefLight() =
    capture(
      pendingRow("Squats felt heavy, finisher went well."),
      ThemeMode.Light,
      "history_list_pending_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pendingDebriefDoubleFontLight() =
    capture(
      pendingRow("Squats felt heavy, finisher went well."),
      ThemeMode.Light,
      "history_list_pending_double_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun pendingDebriefRussianLight() =
    capture(
      pendingRow("Приседания дались тяжело, финиш прошёл хорошо."),
      ThemeMode.Light,
      "history_list_pending_ru_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun pendingDebriefRussianDoubleFontLight() =
    capture(
      pendingRow("Приседания дались тяжело, финиш прошёл хорошо."),
      ThemeMode.Light,
      "history_list_pending_ru_double_font_light",
    )

  private fun pendingRow(text: String) =
    HistoryListUiState.Content(
      listOf(sampleHistoryRows.first().copy(debriefPending = true, debriefText = text)),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun cardMetaDoubleFontLight() =
    capture(
      HistoryListUiState.Content(listOf(sampleHistoryRows.first())),
      ThemeMode.Light,
      "history_card_meta_double_font_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun cardMetaDoubleFontRuLight() =
    capture(
      HistoryListUiState.Content(listOf(sampleHistoryRows.first())),
      ThemeMode.Light,
      "history_card_meta_double_font_ru_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLongLight() = captureRussianLong(ThemeMode.Light, "history_list_ru_long_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.3f)
  fun russianLongIntermediateFontLight() =
    captureRussianLong(ThemeMode.Light, "history_list_ru_long_font_1_3_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLongDoubleFontLight() =
    captureRussianLong(ThemeMode.Light, "history_list_ru_long_large_font_light")

  private fun captureRussianLong(mode: ThemeMode, name: String) {
    val rows =
      listOf(
        sampleHistoryRows.first().copy(title = LONG_RU_TITLE, place = PlaceLabel.Named("Дом")),
        sampleHistoryRows[1].copy(title = "Интервальный меткон", place = PlaceLabel.Named("Дом")),
      )
    capture(HistoryListUiState.Content(rows), mode, name)
    assertTextWithinBounds(compose, LONG_RU_TITLE)
  }

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(HistoryListUiState.Content(sampleHistoryRows), mode, name)
    val chip =
      "${ApplicationProvider.getApplicationContext<Context>().getString(R.string.history_effort_label)} 7"
    assertTextWithinBounds(compose, chip)
    compose.onAllNodesWithText(chip, useUnmergedTree = true).assertCountEquals(1)
  }

  private fun assertSameStartEdge(name: String, title: Rect, card: Rect) {
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "$name starts at ${title.left} while the first card starts at ${card.left}",
      abs(title.left - card.left) <= tolerance,
    )
  }

  private fun capture(state: HistoryListUiState, mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(settings.value) {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = state,
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
