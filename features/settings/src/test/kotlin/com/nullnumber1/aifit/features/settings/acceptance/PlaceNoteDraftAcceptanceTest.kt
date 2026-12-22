package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingMatch
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsSheet
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #701, part 1: nothing typed in the place sheet is lost when the process dies.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class PlaceNoteDraftAcceptanceTest {
  @get:Rule val compose = createEmptyComposeRule()

  private val stage by lazy { PlaceNoteDraftStage(compose, listOf(gym, home)) }

  @After
  fun tearDown() {
    stage.close()
  }

  // Acceptance criterion 1.
  @Test
  fun `a note typed before Home is in the place after the process died`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)
    assertEquals(OLD_NOTE, stage.store.place(HOME).inventoryNote, "setup: the note is pending")

    stage.killAndReopen()

    assertEquals(home.copy(inventoryNote = NEW_NOTE), stage.store.place(HOME))
    stage.openPlace(HOME)
    stage.note.performScrollTo().assertTextContains(NEW_NOTE)
  }

  @Test
  fun `a note cleared before Home is not in the place after the process died`() {
    stage.openPlace(HOME)
    stage.typeNote("")

    stage.killAndReopen()

    assertNull(stage.store.place(HOME).inventoryNote)
  }

  // Acceptance criterion 2.
  @Test
  fun `a name typed before Home is in the place after the process died`() {
    stage.openPlace(HOME)
    stage.typeName(NEW_NAME)
    assertEquals(home.name, stage.store.place(HOME).name, "setup: the name is pending")

    stage.killAndReopen()

    assertEquals(home.copy(name = NEW_NAME), stage.store.place(HOME))
  }

  @Test
  fun `a blank name keeps the stored one and does not hold the note back`() {
    stage.openPlace(HOME)
    stage.typeName(" ")
    stage.typeNote(NEW_NOTE)

    stage.killAndReopen()

    assertEquals(home.copy(inventoryNote = NEW_NOTE), stage.store.place(HOME))
  }

  // Acceptance criterion 3.
  @Test
  fun `a new place is open with every field after the process died`() {
    val typed = fillNewPlace()

    stage.killAndReopen()

    assertEquals(listOf(gym, home), stage.store.rows, "nothing is stored before Save")
    assertEquals(SettingsSheet.Place, stage.sheet)
    assertEquals(typed, stage.draft)
    stage.name.performScrollTo().assertTextContains(NEW_NAME)
    stage.note.performScrollTo().assertTextContains(NEW_NOTE)
  }

  @Test
  fun `Save stores a restored new place once`() {
    val typed = fillNewPlace()
    stage.killAndReopen()
    assertEquals(SettingsSheet.Place, stage.sheet)

    stage.tap(PlaceEditorTags.SAVE)

    assertStoredOnce(typed)
    assertEquals(1, stage.store.writes)
  }

  // Acceptance criterion 4.
  @Test
  fun `a rotation keeps the note of a stored place`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    stage.rotate()

    stage.note.performScrollTo().assertTextContains(NEW_NOTE)
    stage.pressBack()
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `a rotation keeps the draft of a new place`() {
    val typed = fillNewPlace()

    stage.rotate()

    assertEquals(typed, stage.draft)
    stage.note.performScrollTo().assertTextContains(NEW_NOTE)
    assertEquals(listOf(gym, home), stage.store.rows)
  }

  @Test
  fun `Back stores the note`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    stage.pressBack()

    assertNull(stage.sheet)
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `a swipe down stores the note`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    swipeSheetDown()

    assertNull(stage.sheet)
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `Save stores the note`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    stage.tap(PlaceEditorTags.SAVE)

    assertNull(stage.sheet)
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `the equipment picker keeps the note of a stored place`() {
    stage.openPlace(HOME)

    assertPickerKeepsNote()

    stage.pressBack()
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `the equipment picker keeps the note of a new place`() {
    stage.addPlace()

    assertPickerKeepsNote()

    assertEquals(listOf(gym, home), stage.store.rows)
  }

  // Break scenario 1.
  @Test
  fun `typing goes on after Home and return`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    stage.goHome()
    stage.returnToApp()

    assertEquals(SettingsSheet.Place, stage.sheet)
    stage.note.assertIsFocused().assertTextContains(NEW_NOTE)
    stage.note.performTextInput(" and rings")
    compose.waitForIdle()
    stage.note.assertIsFocused().assertTextContains("$NEW_NOTE and rings")
    stage.pressBack()
    assertEquals("$NEW_NOTE and rings", stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `a new place is not stored by Home and return`() {
    val typed = fillNewPlace()

    stage.goHome()
    stage.returnToApp()

    assertEquals(SettingsSheet.Place, stage.sheet)
    assertEquals(typed, stage.draft)
    stage.note.assertIsFocused().assertTextContains(NEW_NOTE)
    assertEquals(listOf(gym, home), stage.store.rows)
  }

  // Break scenario 2.
  @Test
  fun `a new place closed before the process died does not open again`() {
    fillNewPlace()
    stage.pressBack()
    assertNull(stage.sheet, "setup: the sheet is closed")

    stage.killAndReopen()

    assertNull(stage.sheet)
    assertEquals(listOf(gym, home), stage.store.rows)
  }

  @Test
  fun `a new place saved before the process died does not open again`() {
    val typed = fillNewPlace()
    stage.tap(PlaceEditorTags.SAVE)
    assertNull(stage.sheet, "setup: the sheet is closed")

    stage.killAndReopen()

    assertNull(stage.sheet)
    assertStoredOnce(typed)
  }

  @Test
  fun `a stored place closed before the process died does not open again`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)
    stage.pressBack()
    assertNull(stage.sheet, "setup: the sheet is closed")

    stage.killAndReopen()

    assertNull(stage.sheet)
  }

  // Break scenario 4.
  @Test
  fun `two stops with the same note write the place once`() {
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)

    stage.goHome()
    stage.returnToApp()
    stage.goHome()

    assertEquals(1, stage.store.writes)
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `a stop during the write of the first one does not write the place again`() {
    val disk = CompletableDeferred<Unit>()
    stage.openPlace(HOME)
    stage.typeNote(NEW_NOTE)
    stage.store.held = disk

    stage.goHome()
    stage.returnToApp()
    stage.goHome()
    assertTrue(disk.complete(Unit))
    stage.returnToApp()

    assertEquals(1, stage.store.writes)
    assertEquals(NEW_NOTE, stage.store.place(HOME).inventoryNote)
  }

  @Test
  fun `two taps on Save of a restored new place store one place`() {
    val typed = fillNewPlace()
    stage.killAndReopen()
    assertEquals(SettingsSheet.Place, stage.sheet)

    stage.tapTwice(PlaceEditorTags.SAVE)

    assertNull(stage.sheet)
    assertStoredOnce(typed)
  }

  // Break scenario 5.
  @Test
  fun `a place deleted under its open sheet is not written back by a stop`() {
    stage.openPlace(HOME)
    stage.typeName(NEW_NAME)
    stage.typeNote(NEW_NOTE)
    val before = stage.store.writes
    compose.runOnIdle { runBlocking { stage.store.delete(HOME) } }
    compose.waitForIdle()

    stage.goHome()

    assertEquals(listOf(gym), stage.store.rows)
    assertEquals(before, stage.store.writes)
  }

  /** Every field differs from its default. The note is typed last and keeps the focus. */
  private fun fillNewPlace(): PlaceDraft {
    stage.addPlace()
    stage.typeName(NEW_NAME)
    stage.send(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
    stage.send(SettingsEvent.WeatherMatters(true))
    stage.send(SettingsEvent.PlaceItemStatus(rings, EquipmentStatus.Available))
    stage.send(SettingsEvent.PlaceItemStatus(band, EquipmentStatus.Unverified))
    stage.send(SettingsEvent.PickLocation(town))
    stage.typeNote(NEW_NOTE)
    val typed = stage.draft
    assertEquals(NEW_NAME, typed.name, "setup: the name")
    assertEquals(PlaceType.Home, typed.type, "setup: the type")
    assertTrue(typed.weatherMatters, "setup: the weather")
    assertEquals(
      mapOf<EquipmentRef, EquipmentStatus>(
        rings to EquipmentStatus.Available,
        band to EquipmentStatus.Unverified,
      ),
      typed.inventory,
      "setup: the inventory",
    )
    assertNotNull(typed.location, "setup: the location")
    assertEquals(NEW_NOTE, typed.inventoryNote, "setup: the note")
    return typed
  }

  private fun assertStoredOnce(typed: PlaceDraft) {
    val added = stage.store.rows - listOf(gym, home).toSet()
    val expected =
      Place(
        id = typed.id,
        name = NEW_NAME,
        type = PlaceType.Home,
        inventory = typed.inventory,
        weatherMatters = true,
        location = typed.location,
        inventoryNote = NEW_NOTE,
      )
    assertEquals(listOf(expected), added)
  }

  private fun assertPickerKeepsNote() {
    stage.typeNote(NEW_NOTE)
    stage.tap(PlaceEditorTags.ADD_EQUIPMENT)
    assertEquals(SettingsSheet.EquipmentPicker, stage.sheet)

    stage.tap(PlaceEditorTags.PICKER_DONE)

    assertEquals(SettingsSheet.Place, stage.sheet)
    stage.note.performScrollTo().assertTextContains(NEW_NOTE)
  }

  /** The swipe starts on the drag handle, which is right above the title. */
  private fun swipeSheetDown() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val title = context.getString(R.string.settings_sheet_place_title)
    val inSheet = isRoot() and hasAnyDescendant(hasTestTag(PlaceEditorTags.INVENTORY_NOTE))
    val bounds = compose.onNodeWithText(title).performScrollTo().fetchSemanticsNode().boundsInRoot
    val start = Offset(bounds.center.x, bounds.top - with(compose.density) { 30.dp.toPx() })
    compose.onNode(inSheet).performTouchInput {
      swipe(start, Offset(start.x, bottom - 1f), durationMillis = 200)
    }
    compose.waitForIdle()
  }

  private companion object {
    const val HOME = "home"
    const val OLD_NOTE = "One 28 kg kettlebell"
    const val NEW_NOTE = "One 24 kg kettlebell, low ceiling"
    const val NEW_NAME = "Garage"

    val rings = EquipmentRef.BuiltIn(Equipment.Rings)
    val band = EquipmentRef.BuiltIn(Equipment.Band)
    val gym = Place("gym", "Gym", PlaceType.Gym)
    val home = Place(HOME, "Home", PlaceType.Home, inventoryNote = OLD_NOTE)

    /** Two decimals, so the coarse rounding does not change the point. */
    val town = GeocodingMatch("Berlin", "Berlin", "Germany", GeoPoint(52.52, 13.41))
  }
}
