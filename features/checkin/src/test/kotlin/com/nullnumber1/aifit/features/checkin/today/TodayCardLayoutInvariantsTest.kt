package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The today card group keeps its layout invariants across the worst font, locale and width mix. The
 * card uses the longest realistic workout title and the run place sheet uses long place names, so a
 * wrap inside a word or a clipped label is caught instead of being hidden by short sample data. The
 * states come from the screenshot fixtures; no new golden is recorded.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayCardLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val originalScale = animatorDurationScale(resolver)

  // Infinite animations would keep waitForIdle from settling in the invariant helper.
  @Before
  fun pinMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
  }

  @Test
  fun readyCard() {
    render(ready(longWorkout()))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** A hyphenated Russian compound in the card title breaks after its hyphens. */
  @Test
  fun hyphenatedTitleCard() {
    render(ready(longWorkout().copy(title = HYPHENATED_RU_TITLE)))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun unfinishedCard() {
    render(ready(unfinishedWorkout()))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** The longest message that offers Retry. */
  @Test
  fun errorWithRetry() = assertErrorLayout(GenerationErrorKind.RateLimited, R.string.today_retry)

  /** The longest message that offers Settings. */
  @Test
  fun errorWithSettings() =
    assertErrorLayout(GenerationErrorKind.CatalogUnavailable, R.string.today_settings)

  @Test fun runPlaceSheet() = assertRunPlaceSheet(Place("home", "Home", PlaceType.Home))

  /** The only place is a row with an icon; its long name must not break inside a word. */
  @Test fun runPlaceSheetWithOnePlace() = assertRunPlaceSheet()

  private fun assertRunPlaceSheet(vararg others: Place) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            RunPlaceSheetContent(
              state =
                RunPlacesUi(
                  places = listOf(Place(LONG_PLACE_ID, LONG_PLACE, PlaceType.Outdoors), *others),
                  selectedId = LONG_PLACE_ID,
                ),
              onSelect = {},
              onConfirm = {},
              onDismiss = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())
  }

  /** An error without a saved workout: both actions sit below the scrolling message, unclipped. */
  private fun assertErrorLayout(kind: GenerationErrorKind, primaryAction: Int) {
    val state = TodayUiState.Ready(null, 5, false, kind, DayPart.Evening, false)
    var labels = emptyList<String>()
    compose.setContent {
      matrix.Content {
        // Read inside the matrix: the labels follow its locale, not the one of the test context.
        labels = listOf(stringResource(primaryAction), stringResource(R.string.today_dismiss_error))
        AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } }
      }
    }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot())

    val screen = compose.onRoot().fetchSemanticsNode().size
    val actions = labels.map { label ->
      val node = compose.onNode(hasClickAction() and hasText(label)).fetchSemanticsNode()
      // boundsInRoot is already clipped, so the full area comes from the position and the size.
      val area = Rect(node.positionInRoot, node.size.toSize())
      assertTrue(
        "\"$label\" at $area is cut by the screen $screen",
        area.left >= 0f &&
          area.top >= 0f &&
          area.right <= screen.width &&
          area.bottom <= screen.height,
      )
      val visible = node.boundsInRoot
      assertEquals("\"$label\" is clipped in width", area.width, visible.width, 1f)
      assertEquals("\"$label\" is clipped in height", area.height, visible.height, 1f)
      area
    }
    assertTrue("The actions overlap: $actions", actions[0].bottom <= actions[1].top)
  }

  private fun render(state: TodayUiState) {
    compose.setContent {
      matrix.Content { AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } } }
    }
    compose.waitForIdle()
  }

  private fun ready(next: NextWorkoutUi) =
    TodayUiState.Ready(next, 5, false, null, DayPart.Evening, false)

  private fun longWorkout() =
    NextWorkoutUi(
      id = "synthetic-long",
      title = LONG_TITLE,
      estimatedMinutes = 123,
      blocks =
        listOf(
          BlockLine(BlockKind.Warmup, BlockFormat.Flow, 12),
          BlockLine(BlockKind.Strength, BlockFormat.Sets, 123),
          BlockLine(BlockKind.Metcon, BlockFormat.Intervals, 45),
        ),
      inProgress = false,
    )

  private fun unfinishedWorkout() =
    longWorkout().copy(inProgress = true, unfinishedStart = LocalDate.of(2026, 12, 9))

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    const val LONG_TITLE =
      "Интервальная тренировка на беговой дорожке с гантелями в длинной формулировке"
    // The Pixel 7 report title (#525): at fontScale 1 its last part split inside the word.
    const val HYPHENATED_RU_TITLE = "Приседания, жим стоя и связка гребля-махи-подтягивания"
    const val LONG_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    const val LONG_PLACE_ID = "long-place"
  }
}
