package com.nullnumber1.aifit.core.ui.place

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.PlaceType
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A stored name that is a type label in either bundled locale follows the current locale. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceDisplayNameTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `gym examples follow the current English locale`() =
    assertNames(
      PlaceType.Gym,
      "Gym" to "Gym",
      "зал" to "Gym",
      "  Gym  " to "Gym",
      "ЗАЛ" to "Gym",
      "My gym" to "My gym",
      "Зал у дома" to "Зал у дома",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `gym examples follow the current Russian locale`() =
    assertNames(
      PlaceType.Gym,
      "Gym" to "Зал",
      "зал" to "Зал",
      "  gym  " to "Зал",
      "ЗАЛ" to "Зал",
      "My gym" to "My gym",
      "Зал у дома" to "Зал у дома",
    )

  @Test
  fun `home examples follow the current English locale`() =
    assertNames(
      PlaceType.Home,
      "Home" to "Home",
      "дом" to "Home",
      "My home" to "My home",
      "Gym" to "Gym",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `home examples follow the current Russian locale`() =
    assertNames(
      PlaceType.Home,
      "Home" to "Дом",
      "дом" to "Дом",
      "Домашний" to "Домашний",
      "Gym" to "Gym",
    )

  @Test
  fun `outdoors examples follow the current English locale`() =
    assertNames(
      PlaceType.Outdoors,
      "Outdoors" to "Outdoors",
      "улица" to "Outdoors",
      "Outdoors run" to "Outdoors run",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `outdoors examples follow the current Russian locale`() =
    assertNames(
      PlaceType.Outdoors,
      "Outdoors" to "Улица",
      "улица" to "Улица",
      "Outdoors run" to "Outdoors run",
    )

  @Test
  fun `outdoor park examples follow the current English locale`() =
    assertNames(
      PlaceType.OutdoorPark,
      "Outdoor park" to "Outdoor park",
      "парк" to "Outdoor park",
      "OUTDOOR PARK" to "Outdoor park",
      "City park" to "City park",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `outdoor park examples follow the current Russian locale`() =
    assertNames(
      PlaceType.OutdoorPark,
      "Outdoor park" to "Парк",
      "парк" to "Парк",
      "ПАРК" to "Парк",
      "City park" to "City park",
    )

  /** The id is irrelevant: a generated place follows the same rule as the migrated default. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a generated id does not change the rule`() = assertNames(PlaceType.Gym, "Gym" to "Зал")

  @Test
  fun `many places resolve one label set per type`() {
    PlaceTypeLabels.clear()
    val names = listOf("Gym", "Gym", "зал", "  GYM  ", "My gym", "Gym", "Зал у дома")
    var name by mutableStateOf("")
    var type by mutableStateOf(PlaceType.Gym)
    var actual = ""
    compose.setContent { actual = placeDisplayName(name, type) }
    names.forEach { value ->
      name = value
      compose.waitForIdle()
    }
    assertEquals("Зал у дома", actual)
    assertEquals(1, PlaceTypeLabels.resolutionCount)
    assertEquals(1, PlaceTypeLabels.cachedTypeCount)

    name = "Home"
    type = PlaceType.Home
    compose.waitForIdle()
    assertEquals("Home", actual)
    assertEquals(2, PlaceTypeLabels.resolutionCount)
    assertEquals(2, PlaceTypeLabels.cachedTypeCount)
  }

  private fun assertNames(type: PlaceType, vararg cases: Pair<String, String>) {
    var name by mutableStateOf("")
    var actual = ""
    compose.setContent { actual = placeDisplayName(name, type) }
    cases.forEach { (caseName, expected) ->
      name = caseName
      compose.waitForIdle()
      assertEquals(expected, actual, "name=$caseName type=$type")
    }
  }
}
