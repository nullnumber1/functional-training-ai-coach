package com.nullnumber1.aifit.features.history

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.detail.DETAIL_BACK_ICON_TAG
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.HistoryRowUi
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sparseProgress
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** An AI title with a hyphenated Russian compound; on Pixel 7 it split inside a word (#525). */
internal const val HYPHENATED_RU_TITLE = "Приседания, жим стоя и связка гребля-махи-подтягивания"

internal const val LONG_RU_TITLE = "Утренняя силовая тренировка с приседаниями и становой тягой"
internal const val LONG_EN_TITLE = "Morning strength workout with squats and deadlifts"
internal const val LONG_RU_ERROR =
  "Не удалось загрузить тренировку, потому что сохранённая сессия больше недоступна на этом " +
    "устройстве. Повторить попытку после восстановления связи."
internal const val LONG_EN_ERROR =
  "The workout could not be loaded because the stored session is no longer available on this " +
    "device. Try again after the connection is restored."

/** Node-bounds checks for the History and Progress UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryAuditGapsTest {

  @get:Rule val compose = createComposeRule()

  // Item 1: the attendance chart has the same inner padding as the lift chart.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 1 English normal font chart inset`() = checkChartInset()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 English double font chart inset`() = checkChartInset()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 1 Russian normal font chart inset`() = checkChartInset()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 1 Russian double font chart inset`() = checkChartInset()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 1 narrow screen chart inset`() = checkChartInset()

  // Item 2: the trend hint never squeezes the lift chart title.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 2 English normal font lift header`() = checkLiftHeader()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 English double font lift header`() = checkLiftHeader()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 2 Russian normal font lift header`() = checkLiftHeader()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 2 Russian double font lift header`() = checkLiftHeader()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 2 narrow screen lift header`() = checkLiftHeader()

  // Item 3: the status badge never squeezes the workout name.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 3 English normal font row`() = checkListRow()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font row`() = checkListRow()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font row`() = checkListRow()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font row`() = checkListRow()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 narrow screen row`() = checkListRow()

  // Item 4: buttons grow with their glyphs and keep a gap to every edge.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 4 English normal font view switch glyphs`() = checkViewSwitch()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 English view switch glyphs`() = checkViewSwitch()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 4 Russian normal font view switch glyphs`() = checkViewSwitch()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 Russian view switch glyphs`() = checkViewSwitch()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 3f)
  fun `item 4 English triple font view switch grows`() = checkViewSwitch(grows = true)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 3f)
  fun `item 4 Russian triple font view switch grows`() = checkViewSwitch(grows = true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 4 English normal font detail back button glyphs`() = checkBackButton()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 English detail back button glyphs`() = checkBackButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 4 Russian normal font detail back button glyphs`() = checkBackButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 4 detail back button glyphs`() = checkBackButton()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 3f)
  fun `item 4 detail back button grows with tall glyphs`() = checkBackButton()

  // Item 5: the centered error column centers every line of its multiline texts.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `item 5 English normal font error centering`() = checkErrorCentering()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 5 English double font error centering`() = checkErrorCentering()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 5 Russian normal font error centering`() = checkErrorCentering()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 5 Russian double font error centering`() = checkErrorCentering()

  private fun checkChartInset() {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sparseProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val islandLeft = screen.left + px(AppTheme.spacing.l)
    val islandRight = screen.right - px(AppTheme.spacing.l)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workout = context.resources.getQuantityString(R.plurals.progress_attendance_workouts, 1, 1)
    val attendanceDescription = context.getString(CoreR.string.chart_point_spoken, workout, "12")
    val attendance =
      compose
        .onNodeWithContentDescription(attendanceDescription, substring = true)
        .fetchSemanticsNode()
        .boundsInRoot
    // The lift island pads its header and its chart by the same amount, so the title's left edge
    // is the island's inner edge even when the chart itself is scrolled out of the viewport.
    val liftTitle = text(label(R.string.progress_top_set)).boundsInRoot
    assertTrue(
      attendance.left - islandLeft >= px(AppTheme.spacing.xs) - 1f &&
        islandRight - attendance.right >= px(AppTheme.spacing.xs) - 1f,
      "attendance chart keeps no gap to the island: $attendance, $islandLeft, $islandRight",
    )
    assertTrue(
      abs(attendance.left - liftTitle.left) <= px(oneDp),
      "attendance inset differs from the lift chart: $attendance, $liftTitle",
    )
  }

  private fun checkLiftHeader() {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sparseProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    val titleText = label(R.string.progress_top_set)
    val hintText = label(R.string.progress_trend_hint)
    assertWordsWhole(titleText)
    assertGap(text(titleText).boundsInRoot, text(hintText).boundsInRoot, "lift title and hint")
  }

  private fun checkListRow() {
    val rowTitle = if (russian()) LONG_RU_TITLE else LONG_EN_TITLE
    val row =
      HistoryRowUi(
        "long",
        LocalDate.of(2026, 12, 28),
        rowTitle,
        58,
        listOf(BlockKind.Strength),
        7,
        WorkoutStatus.Completed,
        PlaceLabel.Named("Outdoors"),
      )
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(listOf(row)),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    val title = text(rowTitle)
    val badge = text(label(R.string.history_status_completed))
    assertWordsWhole(rowTitle)
    // The badge moves below only when the measured name needs its width. A trailing badge is
    // fine at any font size as long as the words stay whole and the two boxes do not overlap.
    assertGap(title.boundsInRoot, badge.boundsInRoot, "workout name and status badge")
  }

  private fun checkViewSwitch(grows: Boolean = false) {
    compose.setContent { AppTheme { HistoryViewSwitch(HistoryView.Workouts, 12, {}) } }
    val labelText = label(R.string.history_view_workouts)
    val button =
      compose
        .onNode(
          hasText(labelText) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
        )
        .fetchSemanticsNode()
    assertGlyphsInside(button.boundsInRoot, text(labelText).boundsInRoot, "switch label")
    val check =
      compose
        .onNodeWithTag(VIEW_SWITCH_CHECK_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    assertGlyphsInside(button.boundsInRoot, check, "switch check")
    assertTrue(
      button.boundsInRoot.height >= px(AppTheme.sizes.touchTarget) - 1f,
      "switch button clips its glyphs: ${button.boundsInRoot}",
    )
    if (grows) {
      assertTrue(
        button.boundsInRoot.height > px(AppTheme.sizes.touchTarget),
        "switch button does not grow with its label: ${button.boundsInRoot}",
      )
    }
  }

  private fun checkBackButton() {
    compose.setContent {
      AppTheme { HistoryDetailScreen(HistoryDetailUiState.Error(longError()), {}) }
    }
    val labelText = label(R.string.history_detail_back)
    val button =
      compose
        .onNode(
          hasText(labelText) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
        )
        .fetchSemanticsNode()
    assertGlyphsInside(button.boundsInRoot, text(labelText).boundsInRoot, "back label")
    val icon =
      compose
        .onNodeWithTag(DETAIL_BACK_ICON_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    assertGlyphsInside(button.boundsInRoot, icon, "back icon")
    assertTrue(
      button.boundsInRoot.height >= px(AppTheme.sizes.primaryAction) - 1f,
      "back button clips its glyphs: ${button.boundsInRoot}",
    )
  }

  private fun checkErrorCentering() {
    val message = longError()
    compose.setContent {
      AppTheme { HistoryDetailScreen(HistoryDetailUiState.Error(message), {}) }
    }
    assertCentered(message)
    assertCentered(label(R.string.history_detail_error_title))
  }

  private fun assertGlyphsInside(button: Rect, glyph: Rect, name: String) {
    val gap = px(AppTheme.spacing.xs)
    assertTrue(glyph.left - button.left >= gap - 1f, "$name keeps no left gap: $glyph in $button")
    assertTrue(
      button.right - glyph.right >= gap - 1f,
      "$name keeps no right gap: $glyph in $button",
    )
    assertTrue(glyph.top - button.top >= gap - 1f, "$name keeps no top gap: $glyph in $button")
    assertTrue(
      button.bottom - glyph.bottom >= gap - 1f,
      "$name keeps no bottom gap: $glyph in $button",
    )
    assertTrue(
      abs((glyph.top + glyph.bottom) / 2f - (button.top + button.bottom) / 2f) <= px(oneDp),
      "$name centers differ: $glyph in $button",
    )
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
    val result = compose.layoutOf(value)
    for (line in 0 until result.lineCount) {
      val end = result.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == value.length || value[end].isWhitespace(),
        "$value breaks inside a word at $end",
      )
    }
  }

  private fun assertCentered(value: String) {
    val node = compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
    val result = compose.layoutOf(value)
    val center = node.boundsInRoot.width / 2f
    if (result.lineCount == 1) return
    for (line in 0 until result.lineCount) {
      val lineCenter = (result.getLineLeft(line) + result.getLineRight(line)) / 2f
      assertTrue(
        abs(lineCenter - center) <= px(oneDp),
        "$value line $line is not centered: $lineCenter vs $center",
      )
    }
  }

  private fun ComposeTestRule.layoutOf(value: String): TextLayoutResult {
    val node = onAllNodesWithText(value, useUnmergedTree = true)[0].fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $value",
    )
    return layouts.single()
  }

  private fun text(value: String) =
    compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()

  private fun px(dp: Dp): Float = with(compose.density) { dp.toPx() }

  private fun russian(): Boolean = Locale.getDefault().language == "ru"

  private fun longError(): String = if (russian()) LONG_RU_ERROR else LONG_EN_ERROR

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private val oneDp = 1.dp
}
