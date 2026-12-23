package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.assertAnchoredRows
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One suitable place is shown as a fact with an icon, several places stay a choice (#696). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlaceSheetOnePlaceTest {
  @get:Rule val compose = createComposeRule()

  private val options = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
  private var selected: String? = null
  private var confirmed = 0

  @Test
  fun `one place is a row with an icon and start uses it`() {
    setContent(PARK)

    compose.assertAnchoredRows(RUN_PLACE_ROW_TAG)
    compose.onAllNodes(options).assertCountEquals(0)
    compose.onNodeWithText("Riverside Park").assertIsDisplayed().assertHasNoClickAction()
    compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG).assertIsEnabled().performClick()

    assertEquals(1, confirmed)
  }

  @Test
  fun `several places stay a choice`() {
    setContent(PARK, HOME)

    compose.onAllNodesWithTag(RUN_PLACE_ROW_TAG).assertCountEquals(0)
    compose.onAllNodes(options).assertCountEquals(2)
    compose.onNodeWithText("Home").performClick()

    assertEquals(HOME.id, selected)
  }

  @Test fun `start has a play icon with one place`() = assertStartIcon(PARK)

  @Test fun `start has a play icon with several places`() = assertStartIcon(PARK, HOME)

  private fun assertStartIcon(vararg places: Place) {
    setContent(*places)

    compose.onNodeWithTag(RUN_PLACE_CONFIRM_ICON_TAG, useUnmergedTree = true).assertIsDisplayed()
  }

  private fun setContent(vararg places: Place) {
    compose.setContent {
      AppTheme {
        Surface {
          RunPlaceSheetContent(
            state = RunPlacesUi(places.toList(), PARK.id),
            onSelect = { selected = it },
            onConfirm = { confirmed++ },
            onDismiss = {},
          )
        }
      }
    }
  }

  private companion object {
    val PARK = Place("park", "Riverside Park", PlaceType.Outdoors)
    val HOME = Place("home", "Home", PlaceType.Home)
  }
}
