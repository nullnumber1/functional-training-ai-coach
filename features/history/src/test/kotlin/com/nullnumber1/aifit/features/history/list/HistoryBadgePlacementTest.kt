package com.nullnumber1.aifit.features.history.list

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.LONG_EN_TITLE
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import java.time.LocalDate
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The badge yields to a long workout name whenever it would squeeze a word, at any font size. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryBadgePlacementTest {

  @get:Rule val compose = createComposeRule()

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
    compose.setContent {
      AppTheme {
        HistoryListScreen(
          HistoryListUiState.Content(listOf(longRow(title))),
          onOpen = {},
          onOpenProgress = {},
        )
      }
    }
    val name = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      name.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $title",
    )
    val layout = layouts.single()
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == title.length || title[end].isWhitespace(),
        "$title breaks inside a word at $end at font ${compose.density.fontScale}",
      )
    }
    val badge =
      compose
        .onNodeWithText(label(R.string.history_status_completed), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertFalse(
      name.boundsInRoot.overlaps(badge.boundsInRoot),
      "badge overlaps $title at font ${compose.density.fontScale}: " +
        "${name.boundsInRoot}, ${badge.boundsInRoot}",
    )
  }

  private fun longRow(title: String) =
    HistoryRowUi(
      id = "long",
      date = LocalDate.of(2026, 12, 28),
      title = title,
      durationMinutes = 58,
      blockKinds = listOf(BlockKind.Strength),
      effort = 7,
      status = WorkoutStatus.Completed,
      place = PlaceLabel.Named("Outdoors"),
    )

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
