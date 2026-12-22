package com.nullnumber1.aifit.features.history.list

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HYPHENATED_RU_TITLE
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.LONG_RU_TITLE
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Workout rows keep their text clear of clipping and mid-word breaks over the full font, locale and
 * width matrix, including the longest title and place name used elsewhere in the app.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryListLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun rowsKeepLayoutInvariantsAtTheTop() {
    render()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun rowsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    render()
    compose.onNodeWithText(DEBRIEF, useUnmergedTree = true).performScrollTo()
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** A hyphenated Russian compound in the row headline breaks after its hyphens. */
  @Test
  fun hyphenatedTitleRow() {
    render(listOf(rows().first().copy(id = "hyphenated-title", title = HYPHENATED_RU_TITLE)))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun render(rows: List<HistoryRowUi> = rows()) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            HistorySwitcherScreen(
              view = HistoryView.Workouts,
              onSelectView = {},
              listState = HistoryListUiState.Content(rows),
              progressState = ProgressUiState.Loading,
              onOpen = {},
              onSelectExercise = {},
              onRetryLoad = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    private const val DEBRIEF =
      "Приседания дались тяжело, финиш прошёл хорошо, но время вышло больше запланированного"

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    private fun rows() =
      listOf(
        HistoryRowUi(
          id = "long-title",
          date = LocalDate.of(2026, 12, 28),
          title = LONG_RU_TITLE,
          durationMinutes = 158,
          blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon),
          effort = 7,
          status = WorkoutStatus.Completed,
          place = PlaceLabel.Named(LONG_PLACE),
        ),
        HistoryRowUi(
          id = "long-debrief",
          date = LocalDate.of(2026, 12, 22),
          title = "Интервальный меткон с берпи и греблей",
          durationMinutes = 235,
          blockKinds = listOf(BlockKind.Metcon),
          effort = null,
          status = WorkoutStatus.Cancelled,
          place = PlaceLabel.Named(LONG_PLACE),
          debriefPending = true,
          debriefText = DEBRIEF,
        ),
      )
  }
}
