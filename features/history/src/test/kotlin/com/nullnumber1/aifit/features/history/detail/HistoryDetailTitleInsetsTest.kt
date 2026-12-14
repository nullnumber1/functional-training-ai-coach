package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The expanded shared-element title uses the same horizontal gutter as the date and the card. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class HistoryDetailTitleInsetsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `expanded title aligns with the date and the summary card`() {
    val state = sampleDetailContent.copy(title = LONG_TITLE)
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
    compose.waitForIdle()

    val title = compose.onNodeWithTag(DETAIL_TITLE_EXPANDED).fetchSemanticsNode().boundsInRoot
    val date =
      compose
        .onNodeWithText(DATE_FORMATTER.full(sampleDetailContent.date))
        .fetchSemanticsNode()
        .boundsInRoot
    val card = compose.onNodeWithTag(HISTORY_SUMMARY_CARD_TAG).fetchSemanticsNode().boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }

    assertTrue(
      abs(title.left - date.left) <= tolerance,
      "title left ${title.left} differs from date left ${date.left}",
    )
    assertTrue(
      abs(title.right - card.right) <= tolerance,
      "title right ${title.right} differs from card right ${card.right}",
    )
  }

  private companion object {
    const val LONG_TITLE =
      "Push, Row and Jump: Upper Horizontal Focus with a Long Mobility Finisher"
    val DATE_FORMATTER = AppDateFormatter(Locale.forLanguageTag("ru"))
  }
}
