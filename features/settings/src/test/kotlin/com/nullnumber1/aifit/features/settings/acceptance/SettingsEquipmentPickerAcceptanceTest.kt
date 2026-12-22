package com.nullnumber1.aifit.features.settings.acceptance

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/**
 * The settings equipment picker keeps an added item in its results, never resets or removes it on
 * another tap, and offers a custom item only when nothing in the pool matches.
 */
class SettingsEquipmentPickerAcceptanceTest {

  private val dispatcher = StandardTestDispatcher()
  private val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a chosen item stays in the results of the same query`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val vm = viewModel(places)
      advanceUntilIdle()
      openPicker(vm, "treadm")
      advanceUntilIdle()
      assertTrue(pickerResults(vm).any { it.ref == treadmill })

      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()

      assertTrue(
        "The chosen item disappeared from its own query results",
        pickerResults(vm).any { it.ref == treadmill },
      )
    }

  @Test
  fun `a second tap on an added item keeps its status and count`() =
    runTest(dispatcher) {
      val places =
        FakePlaces(
          listOf(home(inventory = mapOf(treadmill to EquipmentStatus.Available))),
        )
      val vm = viewModel(places)
      advanceUntilIdle()
      openPicker(vm, "treadm")
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()

      val stored = places.get("home")!!
      assertEquals(1, stored.inventory.size)
      assertEquals(EquipmentStatus.Available, stored.inventory[treadmill])
    }

  @Test
  fun `a query without a match still offers the custom item`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val pool = FakePool()
      val vm = viewModel(places, pool)
      advanceUntilIdle()
      openPicker(vm, "no such equipment")
      advanceUntilIdle()
      assertTrue(pickerResults(vm).isEmpty())

      vm.onEvent(SettingsEvent.AddCustomEquipment)
      advanceUntilIdle()

      val custom = pool.custom().single()
      assertTrue(EquipmentRef.Custom(custom.id) in places.get("home")!!.inventory)
    }

  @Test
  fun `an added item is shown after leaving the picker and returning with the same query`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val vm = viewModel(places)
      advanceUntilIdle()
      openPicker(vm, "treadm")
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.ClosePicker)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Place("home")))
      vm.onEvent(SettingsEvent.PickerQuery("treadm"))
      advanceUntilIdle()

      assertTrue(pickerResults(vm).any { it.ref == treadmill })
      assertEquals(1, places.get("home")!!.inventory.keys.count { it == treadmill })
    }

  @Test
  fun `a new place closed without save stores nothing`() =
    runTest(dispatcher) {
      val places = FakePlaces()
      val pool = FakePool()
      val vm = viewModel(places, pool)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.AddPlace)
      advanceUntilIdle()
      val id = (vm.state.value as Ready).placeDraft!!.id
      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Place(id)))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.PickerQuery("treadm"))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.ClosePicker)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.Dismiss)
      advanceUntilIdle()

      assertTrue(places.snapshot.isEmpty())
      assertTrue(pool.custom().isEmpty())
    }

  @Test
  fun `a chosen item survives a restart once without a custom item`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val pool = FakePool()
      val first = viewModel(places, pool)
      advanceUntilIdle()
      openPicker(first, "treadm")
      advanceUntilIdle()
      first.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()

      val restarted = viewModel(places, pool)
      advanceUntilIdle()
      restarted.onEvent(SettingsEvent.OpenPlace("home"))
      advanceUntilIdle()

      val restored = (restarted.state.value as Ready).placeDraft!!
      assertEquals(1, restored.inventory.keys.count { it == treadmill })
      assertTrue(pool.custom().isEmpty())
    }

  @Test
  fun `two quick taps on one row add the item once and keep it`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val vm = viewModel(places)
      advanceUntilIdle()
      openPicker(vm, "treadm")
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()

      val stored = places.get("home")!!
      assertEquals(1, stored.inventory.size)
      assertTrue(treadmill in stored.inventory)
      assertTrue(pickerResults(vm).any { it.ref == treadmill })
    }

  @Test
  fun `two quick taps on the custom row create one custom item`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(home()))
      val pool = FakePool()
      val vm = viewModel(places, pool)
      advanceUntilIdle()
      openPicker(vm, "my slider")
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddCustomEquipment)
      vm.onEvent(SettingsEvent.AddCustomEquipment)
      advanceUntilIdle()

      assertEquals(1, pool.custom().count { it.name == "my slider" })
      assertEquals(1, places.get("home")!!.inventory.count { it.key is EquipmentRef.Custom })
    }

  @Test
  fun `an item removed from the place loses the added state and can be added again`() =
    runTest(dispatcher) {
      val places =
        FakePlaces(
          listOf(home(inventory = mapOf(treadmill to EquipmentStatus.Available))),
        )
      val vm = viewModel(places)
      advanceUntilIdle()
      openPicker(vm, "treadm")
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.PlaceItemRemoved(treadmill))
      advanceUntilIdle()

      assertFalse(treadmill in (vm.state.value as Ready).placeDraft!!.inventory)
      assertTrue(pickerResults(vm).any { it.ref == treadmill })

      vm.onEvent(SettingsEvent.PickEquipment(treadmill))
      advanceUntilIdle()
      assertTrue(treadmill in places.get("home")!!.inventory)
      assertTrue(pickerResults(vm).any { it.ref == treadmill })
    }

  @Test
  fun `an existing custom item with the same name is offered instead of a new one`() =
    runTest(dispatcher) {
      val pool = FakePool()
      val existing = pool.add("my slider")
      val ref = EquipmentRef.Custom(existing.id)
      val places = FakePlaces(listOf(home(inventory = mapOf(ref to EquipmentStatus.Available))))
      val vm = viewModel(places, pool)
      advanceUntilIdle()
      openPicker(vm, "my slider")
      advanceUntilIdle()

      assertTrue(pickerResults(vm).any { it.ref == ref })
      assertTrue(
        "An empty result list would offer to create a duplicate custom item",
        pickerResults(vm).isNotEmpty(),
      )
    }

  private fun openPicker(vm: SettingsViewModel, query: String, placeId: String = "home") {
    vm.onEvent(SettingsEvent.OpenPlace(placeId))
    vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Place(placeId)))
    vm.onEvent(SettingsEvent.PickerQuery(query))
  }

  private fun pickerResults(vm: SettingsViewModel) = (vm.state.value as Ready).pickerResults

  private fun home(inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap()) =
    Place("home", "Home", PlaceType.Home, inventory = inventory)

  private fun viewModel(places: FakePlaces, pool: FakePool = FakePool()): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    return SettingsViewModel(
      settings = deps,
      profile = deps.profile,
      equipment = deps,
      backup = deps.backup,
      checker = ai,
      clients = ai,
      documents = SettingsPreviewDocumentIo(),
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      places = places,
      pool = pool,
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
    )
  }
}
