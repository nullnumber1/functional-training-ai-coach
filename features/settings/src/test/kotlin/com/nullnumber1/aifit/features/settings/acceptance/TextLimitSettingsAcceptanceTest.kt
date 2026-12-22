package com.nullnumber1.aifit.features.settings.acceptance

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsSheet
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #702: the name of a place. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitPlaceNameAcceptanceTest : StoredTextLimitRules() {
  override val kept: String
    get() = checkNotNull(state.placeDraft).name

  override fun storeText(text: String) = store(name = text)

  override fun openField() = send(SettingsEvent.OpenPlace("gym"))

  override fun field(): SemanticsNodeInteraction = compose.onNodeWithTag(PlaceEditorTags.NAME)
}

/** Acceptance tests of #702: the search for the location of a place. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitPlaceSearchAcceptanceTest : TextLimitRules() {
  override val kept: String
    get() = state.locationQuery

  override fun openField() = send(SettingsEvent.OpenPlace("gym"))

  override fun field(): SemanticsNodeInteraction =
    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH)
}

/** Acceptance tests of #702: the search for equipment. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitEquipmentSearchAcceptanceTest : TextLimitRules() {
  override val kept: String
    get() = state.query

  override fun openField() {
    send(SettingsEvent.OpenPlace("gym"))
    send(SettingsEvent.OpenPicker(PickerTarget.Place("gym")))
  }

  override fun field(): SemanticsNodeInteraction = compose.onNodeWithTag(PlaceEditorTags.SEARCH)
}

/** Acceptance tests of #702: "About you and your goals". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class TextLimitAboutAcceptanceTest : StoredTextLimitRules() {
  override val kept: String
    get() = state.draft.seed

  override fun storeText(text: String) = store(about = text)

  override fun openField() = send(SettingsEvent.Open(SettingsSheet.Seed))

  override fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

  @Test
  fun `dictation is cut at the end of the text before a whole character`() {
    open("first" + "x".repeat(1_985) + "ENDed")

    dictate("aa\uD83C\uDDEB\uD83C\uDDEE")

    assertTexts("first" + "x".repeat(1_985) + "ENDed aa")
  }
}
