package com.nullnumber1.aifit.features.checkin

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinPlaceChoiceTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `the second place replaces the first selection in English`() {
    assertSinglePlaceChoice()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the second place replaces the first selection in Russian`() {
    assertSinglePlaceChoice()
  }

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `five long place names stay fully visible at double font in a narrow Russian window`() {
    val places = LONG_RUSSIAN_PLACES.mapIndexed { index, name ->
      Place("long-place-$index", name, PlaceType.Gym)
    }
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(places = places, selectedPlaceId = places.first().id),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
          )
        }
      }
    }

    val screenWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
    val rows = places.map { place ->
      compose
        .onNodeWithText(place.name.breakableAfterHyphens())
        .fetchSemanticsNode()
        .boundsInRoot
        .top
    }
    assertTrue("place buttons stayed on one row: $rows", rows.distinct().size > 1)

    places.forEach { place ->
      val shown = place.name.breakableAfterHyphens()
      val button =
        compose.onNodeWithText(shown).performScrollTo().assertIsDisplayed().fetchSemanticsNode()
      val bounds = button.boundsInRoot
      assertTrue(
        "${place.name} is outside the window: $bounds",
        bounds.left >= 0f && bounds.right <= screenWidth,
      )
      val text = compose.onNodeWithText(shown, useUnmergedTree = true).fetchSemanticsNode()
      val textBounds = text.boundsInRoot
      assertTrue(
        "${place.name} is outside its button: $textBounds vs $bounds",
        textBounds.left >= bounds.left - TOLERANCE && textBounds.right <= bounds.right + TOLERANCE,
      )
      val layout = textLayout(shown)
      assertFalse("${place.name} is clipped horizontally", layout.didOverflowWidth)
      assertFalse("${place.name} is clipped vertically", layout.didOverflowHeight)
      assertFalse("${place.name} wraps inside a word", layout.breaksWord())
    }
  }

  private fun assertSinglePlaceChoice() {
    val places =
      listOf(
        Place("downtown", "Downtown", PlaceType.Gym),
        Place("riverside", "Riverside", PlaceType.OutdoorPark),
        Place("hilltop", "Hilltop", PlaceType.Home),
      )
    var selected by mutableStateOf(places.first().id)
    compose.setContent {
      AppTheme {
        Surface {
          CheckinScreen(
            state = CheckinUiState(places = places, selectedPlaceId = selected),
            onMinutes = {},
            onEnergy = {},
            onToggleArea = {},
            onNote = {},
            onGenerate = {},
            onPlace = { selected = it },
          )
        }
      }
    }

    val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
    val placeGroup =
      SemanticsMatcher.expectValue(SemanticsProperties.SelectableGroup, Unit) and
        hasAnyDescendant(hasText(places.first().name))
    compose.onNode(placeGroup).assertExists()
    compose.onAllNodes(radioButton and hasAnyAncestor(placeGroup)).assertCountEquals(places.size)

    compose.onNode(hasText(places.first().name) and radioButton).assertIsSelected()
    compose.onNode(hasText(places[1].name) and radioButton).assertIsNotSelected()

    compose.onNode(hasText(places[1].name) and radioButton).performClick()

    compose.runOnIdle { assertEquals(places[1].id, selected) }
    compose.onAllNodes(isSelected()).assertCountEquals(1)
    compose.onNode(hasText(places[1].name) and radioButton).assertIsSelected()
    compose.onNode(hasText(places.first().name) and radioButton).assertIsNotSelected()
  }

  private fun textLayout(label: String): TextLayoutResult {
    val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
    checkNotNull(action) { "$label has no GetTextLayoutResult action" }
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("$label did not lay out", action(layouts))
    return layouts.single()
  }

  private companion object {
    const val TOLERANCE = 1f

    val LONG_RUSSIAN_PLACES =
      listOf(
        "Физкультурно-оздоровительный комплекс Заречье",
        "Спортивный клуб Северный ветер",
        "Тренажёрный зал на Набережной",
        "Домашняя площадка в гостиной",
        "Парк культуры и отдыха Сосновка",
      )
  }
}
