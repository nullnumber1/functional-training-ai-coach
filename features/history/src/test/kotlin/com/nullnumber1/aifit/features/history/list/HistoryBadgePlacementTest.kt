package com.nullnumber1.aifit.features.history.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.LONG_EN_TITLE
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val HINGE_TITLE = "Hinge, Press and Row-Squat Burner"
private const val FULL_BODY_TITLE = "Full-Body Strength: Deadlift, Press and Squat Engine"
private const val SHORT_TITLE = "Leg Day"
private const val EXTRA_LINES_TITLE = "Full Body Strength Deadlift Press And Squat Engine"

/** The badge never squeezes the name: every row places it below the text at the title's start. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryBadgePlacementTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `hinge title at font 2 gets badge below and full name width`() =
    checkFullWidthWithBadgeBelow(HINGE_TITLE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `full body title at font 2 gets badge below and full name width`() =
    checkFullWidthWithBadgeBelow(FULL_BODY_TITLE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w600dp-h891dp-xxhdpi", fontScale = 2f)
  fun `long title at font 2 wraps at full width with the badge below`() =
    checkFullWidthWithBadgeBelow(EXTRA_LINES_TITLE)

  @Test
  fun `short title at font 1 keeps the badge below and aligned with the title`() {
    show(SHORT_TITLE, WorkoutStatus.Completed)
    val name = compose.onNodeWithText(SHORT_TITLE, useUnmergedTree = true).fetchSemanticsNode()
    val badge = badgeBounds()
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      abs(badge.left - name.boundsInRoot.left) <= tolerance,
      "badge is not aligned with $SHORT_TITLE: ${name.boundsInRoot}, $badge",
    )
    assertTrue(
      badge.top >= name.boundsInRoot.bottom,
      "badge is not below $SHORT_TITLE: ${name.boundsInRoot}, $badge",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian name at font 1 keeps whole words and clear badge`() = checkRow(LONG_RU_TITLE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.3f)
  fun `russian name at font 1 3 keeps whole words and clear badge`() = checkRow(LONG_RU_TITLE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `russian name at font 1 5 keeps whole words and clear badge`() = checkRow(LONG_RU_TITLE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian name at font 2 keeps whole words and clear badge`() = checkRow(LONG_RU_TITLE)

  @Test fun `english name at font 1 keeps whole words and clear badge`() = checkRow(LONG_EN_TITLE)

  @Test
  @Config(fontScale = 1.3f)
  fun `english name at font 1 3 keeps whole words and clear badge`() = checkRow(LONG_EN_TITLE)

  @Test
  @Config(fontScale = 1.5f)
  fun `english name at font 1 5 keeps whole words and clear badge`() = checkRow(LONG_EN_TITLE)

  @Test
  @Config(fontScale = 2f)
  fun `english name at font 2 keeps whole words and clear badge`() = checkRow(LONG_EN_TITLE)

  private fun checkRow(title: String) {
    show(title, WorkoutStatus.Completed)
    val name = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
    val layout = layoutOf(name, title)
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == title.length || title[end].isWhitespace(),
        "$title breaks inside a word at $end at font ${compose.density.fontScale}",
      )
    }
    assertFalse(
      name.boundsInRoot.overlaps(badgeBounds()),
      "badge overlaps $title at font ${compose.density.fontScale}: " +
        "${name.boundsInRoot}, ${badgeBounds()}",
    )
  }

  /** The badge must sit below the name, which then wraps exactly as it does at full width. */
  private fun checkFullWidthWithBadgeBelow(title: String) {
    // The row shows the title with break opportunities after its hyphens (#525); the plain
    // reference text uses the same displayed string so both wrap by the same rules.
    val shown = title.breakableAfterHyphens()
    // One setContent per test: the same tree first shows the row, then a plain text at the width
    // the name occupies once the badge is below.
    val referenceWidth = mutableStateOf<Float?>(null)
    var referenceLines = 0
    compose.setContent {
      AppTheme {
        val widthPx = referenceWidth.value
        if (widthPx == null) {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState =
              HistoryListUiState.Content(listOf(historyRow(title, WorkoutStatus.Cancelled))),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        } else {
          Box(Modifier.width(with(compose.density) { widthPx.toDp() })) {
            Text(
              shown,
              style = MaterialTheme.typography.titleMedium,
              onTextLayout = { referenceLines = it.lineCount },
            )
          }
        }
      }
    }
    compose.waitForIdle()
    val name = compose.onNodeWithText(shown, useUnmergedTree = true).fetchSemanticsNode()
    val layout = layoutOf(name, title)
    val badge = badgeBounds()
    val nameBounds = name.boundsInRoot
    assertTrue(
      badge.top >= nameBounds.bottom,
      "badge did not move below $title: $nameBounds, $badge",
    )
    referenceWidth.value = nameBounds.width
    compose.waitForIdle()
    assertEquals(
      referenceLines,
      layout.lineCount,
      "$title does not wrap like plain text at the full row width",
    )
    assertTrue(layout.lineCount <= 4, "$title wrapped into ${layout.lineCount} lines")
  }

  private fun badgeBounds(): Rect =
    compose
      .onNodeWithTag(HISTORY_STATUS_BADGE_TAG, useUnmergedTree = true)
      .fetchSemanticsNode()
      .boundsInRoot

  private fun show(title: String, status: WorkoutStatus) {
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(listOf(historyRow(title, status))),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
      }
    }
    compose.waitForIdle()
  }

  private fun layoutOf(name: SemanticsNode, text: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      name.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $text",
    )
    return layouts.single()
  }

  private fun historyRow(title: String, status: WorkoutStatus) =
    HistoryRowUi(
      id = "long",
      date = LocalDate.of(2026, 12, 28),
      title = title,
      durationMinutes = 58,
      blockKinds = listOf(BlockKind.Strength),
      effort = 7,
      status = status,
      place = PlaceLabel.Named("Outdoors"),
    )
}
