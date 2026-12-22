package com.nullnumber1.aifit.features.settings.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

class SettingsPlacesViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a new home place starts empty and gets weather by type`() =
    runTest(dispatcher) {
      val places = FakePlaces()
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.PlaceName("Home"))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
      advanceUntilIdle()
      assertFalse((vm.state.value as Ready).placeDraft!!.weatherMatters)
      assertTrue((vm.state.value as Ready).placeDraft!!.inventory.isEmpty())

      vm.onEvent(SettingsEvent.SavePlace)
      advanceUntilIdle()
      val stored = places.observeAll().first().single { it.name == "Home" }
      assertEquals(PlaceType.Home, stored.type)
      assertFalse(stored.weatherMatters)
      assertTrue(stored.inventory.isEmpty())
    }

  @Test
  fun `outdoor places default to weather matters`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.PlaceName("Park"))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.OutdoorPark))
      advanceUntilIdle()
      assertTrue((vm.state.value as Ready).placeDraft!!.weatherMatters)
      vm.onEvent(SettingsEvent.SavePlace)
      advanceUntilIdle()
      assertTrue(vm.content.places.single { it.name == "Park" }.weatherMatters)
    }

  @Test
  fun `a new gym place starts from the gym set`() =
    runTest(dispatcher) {
      val places = FakePlaces()
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.PlaceName("Garage"))
      advanceUntilIdle()
      // F2: the gym set, including rings, a wall ball and the extra unverified items.
      val gymRefs =
        setOf(
            Equipment.Barbell,
            Equipment.Dumbbell,
            Equipment.Kettlebell,
            Equipment.PullUpBar,
            Equipment.Box,
            Equipment.MedicineBall,
            Equipment.Rower,
            Equipment.SkiErg,
            Equipment.AirBike,
            Equipment.AirRunner,
            Equipment.JumpRope,
            Equipment.Rings,
            Equipment.WallBall,
            Equipment.Bench,
            Equipment.Cable,
            Equipment.Band,
          )
          .map(EquipmentRef::BuiltIn)
          .toSet()
      assertEquals(gymRefs, (vm.state.value as Ready).placeDraft!!.inventory.keys)
      vm.onEvent(SettingsEvent.SavePlace)
      advanceUntilIdle()
      val stored = places.observeAll().first().single { it.name == "Garage" }
      assertEquals(gymRefs, stored.inventory.keys)
      assertFalse(stored.weatherMatters)
    }

  @Test
  fun `inventory uses suggestions search and a custom item`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val pool = FakePool()
      val vm = viewModel(places = places, pool = pool)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Place("gym")))
      advanceUntilIdle()
      assertTrue(
        (vm.state.value as Ready).pickerSuggestions.any {
          it.ref == EquipmentRef.BuiltIn(Equipment.Kettlebell)
        },
      )

      vm.onEvent(SettingsEvent.PickEquipment(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      advanceUntilIdle()
      val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
      assertEquals(EquipmentStatus.Unverified, places.get("gym")!!.inventory[kettlebell])

      vm.onEvent(SettingsEvent.PickerQuery("treadmill"))
      advanceUntilIdle()
      assertTrue(
        (vm.state.value as Ready).pickerResults.any {
          it.ref == EquipmentRef.BuiltIn(Equipment.Treadmill)
        },
      )
      vm.onEvent(SettingsEvent.PickEquipment(EquipmentRef.BuiltIn(Equipment.Treadmill)))
      advanceUntilIdle()
      assertTrue(EquipmentRef.BuiltIn(Equipment.Treadmill) in places.get("gym")!!.inventory)

      vm.onEvent(SettingsEvent.PickerQuery("my slider"))
      advanceUntilIdle()
      assertFalse((vm.state.value as Ready).pickerResults.any { it.ref is EquipmentRef.Custom })
      vm.onEvent(SettingsEvent.AddCustomEquipment)
      advanceUntilIdle()
      val custom = pool.custom().single { it.name == "my slider" }
      assertTrue(EquipmentRef.Custom(custom.id) in places.get("gym")!!.inventory)

      vm.onEvent(SettingsEvent.PlaceItemStatus(kettlebell, EquipmentStatus.Available))
      vm.onEvent(SettingsEvent.PlaceItemRemoved(EquipmentRef.BuiltIn(Equipment.Treadmill)))
      advanceUntilIdle()
      assertEquals(EquipmentStatus.Available, places.get("gym")!!.inventory[kettlebell])
      assertFalse(EquipmentRef.BuiltIn(Equipment.Treadmill) in places.get("gym")!!.inventory)
    }

  @Test
  fun `a typed name is stored trimmed only when the field loses focus`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceName("Gar"))
      vm.onEvent(SettingsEvent.PlaceName(" Garage "))
      advanceUntilIdle()
      assertEquals("Gym", places.get("gym")!!.name)
      assertTrue(places.upsertedNames.isEmpty())

      vm.onEvent(SettingsEvent.PlaceNameDone)
      advanceUntilIdle()
      assertEquals("Garage", places.get("gym")!!.name)
      assertEquals(listOf("Garage"), places.upsertedNames)
    }

  @Test
  fun `an inventory note is stored on focus loss and cleared as null`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceInventoryNote("One 28 kg kettlebell"))
      advanceUntilIdle()
      assertNull(places.get("gym")!!.inventoryNote)

      vm.onEvent(SettingsEvent.PlaceInventoryNoteDone)
      advanceUntilIdle()
      assertEquals("One 28 kg kettlebell", places.get("gym")!!.inventoryNote)

      vm.onEvent(SettingsEvent.PlaceInventoryNote(""))
      vm.onEvent(SettingsEvent.PlaceInventoryNoteDone)
      advanceUntilIdle()
      assertNull(places.get("gym")!!.inventoryNote)
    }

  @Test
  fun `closing the sheet stores a pending name`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceName("Garage"))
      vm.onEvent(SettingsEvent.Dismiss)
      advanceUntilIdle()
      assertEquals("Garage", places.get("gym")!!.name)
    }

  @Test
  fun `clearing an existing place name keeps the stored name and reports no error`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceName(""))
      advanceUntilIdle()

      assertEquals("Gym", places.get("gym")!!.name)
      assertNull((vm.state.value as Ready).content.message)
      assertEquals("", (vm.state.value as Ready).placeDraft!!.name)
      assertTrue((vm.state.value as Ready).placeDraft!!.nameError)
    }

  @Test
  fun `typing then clearing the name never writes a blank name`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()
      val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceName("Garage"))
      vm.onEvent(SettingsEvent.PlaceName(" "))
      vm.onEvent(SettingsEvent.PlaceNameDone)
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
      vm.onEvent(SettingsEvent.WeatherMatters(true))
      vm.onEvent(SettingsEvent.PlaceItemStatus(kettlebell, EquipmentStatus.Available))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Dismiss)
      advanceUntilIdle()

      assertTrue(places.upsertedNames.isNotEmpty())
      assertTrue(places.upsertedNames.all { it == "Gym" }, places.upsertedNames.toString())
      val stored = places.get("gym")!!
      assertEquals("Gym", stored.name)
      assertEquals(PlaceType.Home, stored.type)
      assertEquals(EquipmentStatus.Available, stored.inventory[kettlebell])
    }

  @Test
  fun `a deleted place is not written back when its sheet closes`() =
    runTest(dispatcher) {
      val places =
        FakePlaces(
          listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)),
        )
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("home"))
      vm.onEvent(SettingsEvent.PlaceName("Garage"))
      vm.onEvent(SettingsEvent.DeletePlace)
      vm.onEvent(SettingsEvent.DeletePlaceConfirm)
      advanceUntilIdle()

      assertNull(places.get("home"))
      assertEquals(listOf("gym"), places.snapshot.map { it.id })
    }

  @Test
  fun `delete confirmation keeps the place until it is confirmed`() =
    runTest(dispatcher) {
      val places =
        FakePlaces(
          listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)),
        )
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("home"))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.DeletePlace)
      advanceUntilIdle()
      assertTrue((vm.state.value as Ready).placeDeleteConfirmation)
      assertEquals(2, places.snapshot.size)

      vm.onEvent(SettingsEvent.DeletePlaceDismiss)
      advanceUntilIdle()
      assertFalse((vm.state.value as Ready).placeDeleteConfirmation)
      assertEquals(2, places.snapshot.size)

      vm.onEvent(SettingsEvent.DeletePlace)
      vm.onEvent(SettingsEvent.DeletePlaceConfirm)
      advanceUntilIdle()
      assertNull(places.get("home"))
    }

  @Test
  fun `type change on an unedited new place resets inventory and weather default`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.PlaceName("Park"))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Outdoors))
      advanceUntilIdle()
      val draft = (vm.state.value as Ready).placeDraft!!
      assertTrue(draft.weatherMatters)
      assertTrue(draft.inventory.isEmpty())
      vm.onEvent(SettingsEvent.SavePlace)
      advanceUntilIdle()
      val stored = vm.content.places.single { it.name == "Park" }
      assertTrue(stored.weatherMatters)
      assertTrue(stored.inventory.isEmpty())
    }

  @Test
  fun `type change after adding an item keeps the edited inventory`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.AddPlace)
      advanceUntilIdle()
      val id = (vm.state.value as Ready).placeDraft!!.id
      val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)

      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Place(id)))
      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      vm.onEvent(SettingsEvent.ClosePicker)
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
      advanceUntilIdle()

      val draft = (vm.state.value as Ready).placeDraft!!
      assertTrue(treadmill in draft.inventory)
      assertEquals(PlaceType.Home, draft.type)
    }

  @Test
  fun `type change after removing an item keeps the edited inventory`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.AddPlace)
      val barbell = EquipmentRef.BuiltIn(Equipment.Barbell)

      vm.onEvent(SettingsEvent.PlaceItemRemoved(barbell))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Gym))
      advanceUntilIdle()

      val draft = (vm.state.value as Ready).placeDraft!!
      assertFalse(barbell in draft.inventory)
      assertEquals(PlaceType.Gym, draft.type)
    }

  @Test
  fun `type change keeps the weather switch once the user touched it`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.WeatherMatters(true))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Home))
      advanceUntilIdle()

      assertTrue((vm.state.value as Ready).placeDraft!!.weatherMatters)
    }

  @Test
  fun `type change updates the weather default of an existing untouched place`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.Outdoors))
      advanceUntilIdle()

      assertTrue((vm.state.value as Ready).placeDraft!!.weatherMatters)
      assertTrue(places.get("gym")!!.weatherMatters)
    }

  @Test
  fun `type change keeps a stored weather choice that differs from the type default`() =
    runTest(dispatcher) {
      val places =
        FakePlaces(listOf(Place("park", "Park", PlaceType.Outdoors, weatherMatters = false)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("park"))
      vm.onEvent(SettingsEvent.PlaceTypeChanged(PlaceType.OutdoorPark))
      advanceUntilIdle()

      assertFalse((vm.state.value as Ready).placeDraft!!.weatherMatters)
      assertFalse(places.get("park")!!.weatherMatters)
    }

  @Test
  fun `carried picker toggles items without statuses`() =
    runTest(dispatcher) {
      val carried = FakeCarried()
      val vm = viewModel(carried = carried)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Carried))
      vm.onEvent(SettingsEvent.PickEquipment(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      advanceUntilIdle()
      assertTrue(EquipmentRef.BuiltIn(Equipment.Kettlebell) in carried.current())

      vm.onEvent(SettingsEvent.PickEquipment(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      advanceUntilIdle()
      assertFalse(EquipmentRef.BuiltIn(Equipment.Kettlebell) in carried.current())
    }

  @Test
  fun `the last place stays after a delete attempt`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      advanceUntilIdle()
      val opened = vm.state.value as Ready
      assertNotNull(opened.placeDraft)
      assertFalse(opened.canDeletePlace)

      vm.state.test {
        vm.onEvent(SettingsEvent.DeletePlace)
        advanceUntilIdle()
        assertEquals(1, (awaitItem() as Ready).content.places.size)
        cancelAndIgnoreRemainingEvents()
      }
    }

  private val SettingsViewModel.content: com.nullnumber1.aifit.features.settings.SettingsUiState
    get() = (state.value as Ready).content

  private fun viewModel(
    places: FakePlaces = FakePlaces(),
    pool: FakePool = FakePool(),
    carried: FakeCarried = FakeCarried(),
  ): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val scope = CoroutineScope(dispatcher)
    return SettingsViewModel(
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
      pool = pool,
      carried = carried,
      appScope = scope,
    )
  }
}
