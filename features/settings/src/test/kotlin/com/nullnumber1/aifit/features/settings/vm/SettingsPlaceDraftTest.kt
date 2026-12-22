package com.nullnumber1.aifit.features.settings.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** What is typed in the place sheet survives a stop of the app and the death of its process. */
class SettingsPlaceDraftTest {
  private val dispatcher = StandardTestDispatcher()
  private val rows = FakePlaces(listOf(gym, home))
  private val places = GatedPlaces(rows)
  private var savedState = SavedStateHandle()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a stop stores the name and the note with one write`() =
    runTest(dispatcher) {
      val vm = opened()
      vm.typeBoth()

      vm.send(SettingsEvent.AppStopped)

      assertEquals(home.copy(name = NAME, inventoryNote = NOTE), rows.get(HOME))
      assertEquals(1, rows.upsertedNames.size)
    }

  @Test
  fun `a stop without typed text writes nothing`() =
    runTest(dispatcher) {
      val vm = opened()

      vm.send(SettingsEvent.AppStopped)

      assertTrue(rows.upsertedNames.isEmpty())
    }

  @Test
  fun `closing the sheet while the write of a stop runs does not write again`() =
    runTest(dispatcher) {
      val vm = opened()
      vm.typeBoth()
      val disk = CompletableDeferred<Unit>()
      places.gate = disk

      vm.send(SettingsEvent.AppStopped)
      vm.send(SettingsEvent.Dismiss)
      disk.complete(Unit)
      advanceUntilIdle()

      assertEquals(1, rows.upsertedNames.size)
      assertEquals(NOTE, rows.get(HOME)?.inventoryNote)
    }

  @Test
  fun `text typed while a write runs is stored by the next stop`() =
    runTest(dispatcher) {
      val vm = opened()
      vm.typeBoth()
      val disk = CompletableDeferred<Unit>()
      places.gate = disk

      vm.send(SettingsEvent.AppStopped)
      vm.send(SettingsEvent.PlaceInventoryNote("$NOTE, rings"))
      disk.complete(Unit)
      vm.send(SettingsEvent.AppStopped)

      assertEquals("$NOTE, rings", rows.get(HOME)?.inventoryNote)
    }

  @Test
  fun `a failed write is repeated by the next stop`() =
    runTest(dispatcher) {
      val vm = opened()
      vm.typeBoth()
      places.fail = true
      vm.send(SettingsEvent.AppStopped)
      assertEquals(home, rows.get(HOME))

      places.fail = false
      vm.send(SettingsEvent.AppStopped)

      assertEquals(home.copy(name = NAME, inventoryNote = NOTE), rows.get(HOME))
    }

  @Test
  fun `a place deleted under its sheet is neither written back nor kept as a new one`() =
    runTest(dispatcher) {
      val vm = opened()
      vm.typeBoth()
      rows.delete(HOME)
      advanceUntilIdle()

      vm.send(SettingsEvent.PlaceInventoryNote("$NOTE, rings"))
      vm.send(SettingsEvent.AppStopped)

      assertNull(rows.get(HOME))
      assertNull(reopened().ready.sheet)
    }

  @Test
  fun `a new place is restored under its open picker and saved once`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.fillNew()
      vm.send(SettingsEvent.OpenPicker(PickerTarget.Place("new")))
      vm.send(SettingsEvent.PickEquipment(rings))
      vm.send(SettingsEvent.AppStopped)
      val typed = assertNotNull(vm.ready.placeDraft)
      assertTrue(rows.upsertedNames.isEmpty())

      val restored = reopened()

      assertEquals(SettingsSheet.Place, restored.ready.sheet)
      assertEquals(typed, restored.ready.placeDraft)
      assertFalse(restored.ready.placeExists)
      assertEquals(EquipmentStatus.Unverified, typed.inventory[rings])

      restored.send(SettingsEvent.SavePlace)
      assertEquals(listOf(NAME), rows.upsertedNames)
      assertNull(restored.ready.sheet)
      assertNull(reopened().ready.sheet)
    }

  @Test
  fun `a new place is restored under its open map`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.fillNew()
      vm.send(SettingsEvent.OpenMap())
      assertEquals(SettingsSheet.Map, vm.ready.sheet)

      assertEquals(SettingsSheet.Place, reopened().ready.sheet)
    }

  @Test
  fun `a closed new place is not restored`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.fillNew()

      vm.send(SettingsEvent.Dismiss)

      assertNull(reopened().ready.sheet)
      assertEquals(listOf(gym, home), rows.snapshot)
    }

  @Test
  fun `the sheet of a stored place is not restored`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.fillNew()
      vm.send(SettingsEvent.OpenPlace(HOME))
      vm.typeBoth()

      val restored = reopened()

      assertNull(restored.ready.sheet)
      assertNull(restored.ready.placeDraft)
    }

  @Test
  fun `a saved draft that cannot be read opens no sheet`() =
    runTest(dispatcher) {
      savedState[KEY_NEW_PLACE] = "{"

      assertNull(viewModel().ready.sheet)
    }

  private fun TestScope.opened(): SettingsViewModel =
    viewModel().also { it.onEvent(SettingsEvent.OpenPlace(HOME)) }

  /** The process has died: only the storage and the saved state are left. */
  private fun TestScope.reopened(): SettingsViewModel {
    advanceUntilIdle()
    val saved = savedState
    savedState = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
    return viewModel()
  }

  private fun SettingsViewModel.typeBoth() {
    onEvent(SettingsEvent.PlaceName(NAME))
    onEvent(SettingsEvent.PlaceInventoryNote(NOTE))
  }

  private fun SettingsViewModel.fillNew() {
    onEvent(SettingsEvent.AddPlace)
    onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
    onEvent(SettingsEvent.WeatherMatters(true))
    typeBoth()
  }

  private val SettingsViewModel.ready: Ready
    get() = state.value as Ready

  private fun SettingsViewModel.send(event: SettingsEvent) {
    onEvent(event)
    dispatcher.scheduler.advanceUntilIdle()
  }

  private fun TestScope.viewModel(): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val vm =
      SettingsViewModel(
        deps,
        deps.profile,
        deps,
        deps.backup,
        SettingsPreviewAi(),
        SettingsPreviewAi(),
        SettingsPreviewDocumentIo(),
        Clock.System,
        ZoneId.of("UTC"),
        places = places,
        pool = FakePool(),
        carried = FakeCarried(),
        appScope = CoroutineScope(dispatcher),
        savedState = savedState,
      )
    advanceUntilIdle()
    return vm
  }

  /** A write can be held or can fail before it reaches [rows]. */
  private class GatedPlaces(private val rows: FakePlaces) : PlaceRepository by rows {
    var gate: CompletableDeferred<Unit>? = null
    var fail = false

    override suspend fun upsert(place: Place) {
      gate?.await()
      check(!fail) { "synthetic write failure" }
      rows.upsert(place)
    }
  }

  private companion object {
    const val HOME = "home"
    const val NAME = "Garage"
    const val NOTE = "One 24 kg kettlebell"
    val rings = EquipmentRef.BuiltIn(Equipment.Rings)
    val gym = Place("gym", "Gym", PlaceType.Gym)
    val home = Place(HOME, "Home", PlaceType.Home, inventoryNote = "Low ceiling")
  }
}
