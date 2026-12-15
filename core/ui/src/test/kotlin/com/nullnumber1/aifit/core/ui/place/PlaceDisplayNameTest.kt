package com.nullnumber1.aifit.core.ui.place

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The default gym follows the locale; a renamed place keeps its typed name (#327). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceDisplayNameTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `default place uses the English gym name`() = assertName(DEFAULT_PLACE_ID, "Gym", "Gym")

  @Test
  fun `renamed default place keeps the typed name`() =
    assertName(DEFAULT_PLACE_ID, "Home gym", "Home gym")

  @Test
  fun `another place with the default name is not localized`() = assertName("other", "Gym", "Gym")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `default place uses the Russian gym name`() = assertName(DEFAULT_PLACE_ID, "Gym", "Зал")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `renamed default place keeps the typed Russian name`() =
    assertName(DEFAULT_PLACE_ID, "Домашний зал", "Домашний зал")

  private fun assertName(id: String, name: String, expected: String) {
    var actual = ""
    compose.setContent { actual = placeDisplayName(id, name) }
    assertEquals(expected, actual)
  }
}
