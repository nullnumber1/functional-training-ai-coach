package com.nullnumber1.aifit.features.checkin

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.data.inventory.DefaultInventory
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Check-in keeps its inputs and chips readable across the full matrix. States mirror
 * CheckinScreenScreenshotTest with the longest localized exercise name and a three-digit load in
 * the note; no reference images are added or re-recorded.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    private const val LONG_EXERCISE =
      "Растяжка лёжа на животе с отведением согнутой ноги к противоположной руке"
    private const val LONG_PLACE_NAME = "Физкультурно-оздоровительный комплекс Заречье"
    private const val LONG_NOTE = "Сегодня сделал " + LONG_EXERCISE + " и присед 120 кг"
  }

  @Test
  fun emptyStateKeepsLayoutInvariants() {
    render(CheckinUiState())
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun filledStateWithLongNoteKeepsLayoutInvariants() {
    render(filledState().copy(note = LONG_NOTE))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun partnerStateKeepsLayoutInvariants() {
    render(filledState().copy(note = LONG_NOTE, withPartner = true))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun placesAndCarriedKeepLayoutInvariants() {
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val base = filledState()
    render(
      base.copy(
        places =
          listOf(
            Place(DefaultInventory.GYM_ID, DefaultInventory.GYM_NAME, PlaceType.Gym),
            Place("long-place", LONG_PLACE_NAME, PlaceType.OutdoorPark),
          ),
        selectedPlaceId = "long-place",
        carriedPool = setOf(kettlebell, EquipmentRef.BuiltIn(Equipment.Band)),
        carried = setOf(kettlebell),
      ),
    )
    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun filledState() =
    CheckinUiState(
      minutes = CheckinUiState.LONG_MINUTES,
      energy = 4,
      soreAreas = setOf(BodyArea.LowerBack, BodyArea.Neck),
      note = "Rack is busy",
    )

  private fun render(state: CheckinUiState) {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            CheckinScreen(
              state = state,
              onMinutes = {},
              onEnergy = {},
              onToggleArea = {},
              onNote = {},
              onGenerate = {},
              onTogglePartner = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }
}
