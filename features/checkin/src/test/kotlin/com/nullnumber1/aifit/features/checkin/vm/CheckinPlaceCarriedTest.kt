package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Place pre-selection and carried equipment from the history reach the generated check-in (F3). */
class CheckinPlaceCarriedTest {

  private val dispatcher = StandardTestDispatcher()
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  private val bands = EquipmentRef.BuiltIn(Equipment.Band)

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `place defaults and carried ticks reach the generated checkin`() =
    runTest(dispatcher) {
      val generator = optionsGenerator()
      val viewModel = CheckinViewModel(generator)
      advanceUntilIdle()
      assertEquals("home", viewModel.state.value.form.selectedPlaceId)
      assertEquals(setOf(bands), viewModel.state.value.form.carried)
      assertTrue(viewModel.state.value.form.carriedVisible)

      viewModel.onEvent(CheckinReducer.Event.PlaceSelected("gym"))
      assertFalse(viewModel.state.value.form.carriedVisible)
      assertEquals(emptySet(), viewModel.state.value.form.carried)

      viewModel.onEvent(CheckinReducer.Event.PlaceSelected("home"))
      assertEquals(setOf(bands), viewModel.state.value.form.carried)
      viewModel.onEvent(CheckinReducer.Event.CarriedToggled(kettlebell))
      assertEquals(setOf(bands, kettlebell), viewModel.state.value.form.carried)

      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(40))
      viewModel.generate()
      advanceUntilIdle()
      assertEquals(
        Checkin(40, null, emptyList(), null, "home", setOf(bands, kettlebell)),
        generator.calls.single(),
      )
    }

  @Test
  fun `saved place and carried choices survive recreation but a deleted place does not`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first =
        CheckinViewModel(
          FakeGenerator().apply { options = options().copy(places = options().places + park()) },
          savedState = handle,
        )
      advanceUntilIdle()
      assertEquals("home", first.state.value.form.selectedPlaceId)
      // A non-default place, so only the saved key can bring it back.
      first.onEvent(CheckinReducer.Event.PlaceSelected("park"))
      first.onEvent(CheckinReducer.Event.CarriedToggled(kettlebell))

      val restored =
        CheckinViewModel(
          FakeGenerator().apply { options = options().copy(places = options().places + park()) },
          savedState = handle.copied(),
        )
      advanceUntilIdle()
      assertEquals("park", restored.state.value.form.selectedPlaceId)
      assertEquals(setOf(kettlebell), restored.state.value.form.carried)

      first.onEvent(CheckinReducer.Event.PlaceSelected("home"))
      first.onEvent(CheckinReducer.Event.CarriedToggled(kettlebell))

      val deleted =
        CheckinViewModel(
          FakeGenerator().apply { options = options().copy(places = listOf(gym())) },
          savedState = handle,
        )
      advanceUntilIdle()
      assertEquals("gym", deleted.state.value.form.selectedPlaceId)
      assertEquals(emptySet(), deleted.state.value.form.carried)
    }

  @Test
  fun `generate before the options arrive sends nothing`() =
    runTest(dispatcher) {
      val generator = optionsGenerator()
      val viewModel = CheckinViewModel(generator)
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(40))
      assertFalse(viewModel.state.value.form.canGenerate)
      viewModel.generate()
      viewModel.generate()
      advanceUntilIdle()
      assertTrue(generator.calls.isEmpty())

      viewModel.generate()
      advanceUntilIdle()
      assertEquals("home", generator.calls.single()?.placeId)
    }

  @Test
  fun `a restored deleted place is never sent by retry`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle(mapOf("minutes" to 40, "place" to "deleted"))
      val generator = optionsGenerator()
      val viewModel = CheckinViewModel(generator, savedState = handle)
      viewModel.retry()
      advanceUntilIdle()
      assertTrue(generator.calls.isEmpty())
      assertEquals("home", viewModel.state.value.form.selectedPlaceId)

      viewModel.retry()
      advanceUntilIdle()
      assertEquals("home", generator.calls.single()?.placeId)
    }

  @Test
  fun `failed options read shows an error and retry reloads options`() =
    runTest(dispatcher) {
      val generator = optionsGenerator().apply { failOptionsOnce = true }
      val viewModel = CheckinViewModel(generator)
      advanceUntilIdle()
      assertTrue(viewModel.state.value.optionsError)
      assertTrue(viewModel.state.value.form.optionsFailed)

      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(40))
      viewModel.generate()
      advanceUntilIdle()
      assertTrue(generator.calls.isEmpty())

      viewModel.retryOptions()
      advanceUntilIdle()
      assertFalse(viewModel.state.value.optionsError)
      assertFalse(viewModel.state.value.form.optionsFailed)
      assertEquals("home", viewModel.state.value.form.selectedPlaceId)

      viewModel.generate()
      advanceUntilIdle()
      assertEquals(1, generator.calls.size)
    }

  private fun optionsGenerator(): FakeGenerator =
    FakeGenerator(GenerationOutcome.Generated("w1")).apply { options = options() }

  private fun options(): CheckinOptions =
    CheckinOptions(
      places = listOf(gym(), Place("home", "Home", PlaceType.Home)),
      carriedPool = setOf(bands, kettlebell),
      workouts =
        listOf(
          workout("last-home")
            .copy(
              checkin = Checkin(60, null, emptyList(), null, "home", setOf(bands)),
            ),
        ),
    )

  private fun gym() = Place("gym", "Gym", PlaceType.Gym)

  private fun park() = Place("park", "Park", PlaceType.OutdoorPark)

  /** A fresh handle from the saved entries, as after process death. */
  private fun SavedStateHandle.copied(): SavedStateHandle =
    SavedStateHandle(keys().associateWith { get<Any?>(it) })
}
