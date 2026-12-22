package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertCenteredIconLabel
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** Today without a workout: the icon of the primary action stays next to its wrapped label. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayPrimaryActionLabelTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun iconAndLabelFormOneCenteredGroup() {
    val state = TodayUiState.Ready(null, 5, false, null, DayPart.Evening, false)
    compose.setContent {
      matrix.Content { AppTheme { Surface { TodayScreen(state, {}, {}, {}, {}, {}) } } }
    }
    compose.waitForIdle()

    // The measurement copy of the actions is never placed; only the placed node is on screen.
    val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }
    compose.assertCenteredIconLabel(
      compose.onNode(hasTestTag(TodayActionTags.PRIMARY) and placed),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "font={0} locale={1} width={2}")
    fun configurations(): List<Array<Any>> =
      listOf(1f, 2f).flatMap { scale ->
        listOf("en", "ru").flatMap { locale ->
          listOf(360, 411).map { width -> arrayOf<Any>(scale, locale, width) }
        }
      }
  }
}
