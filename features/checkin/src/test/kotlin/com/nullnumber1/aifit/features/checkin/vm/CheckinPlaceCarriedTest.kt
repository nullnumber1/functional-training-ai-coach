package com.nullnumber1.aifit.features.checkin.vm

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

  private fun optionsGenerator(): FakeGenerator =
    FakeGenerator(GenerationOutcome.Generated("w1")).apply {
      options =
        CheckinOptions(
          places =
            listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)),
          carriedPool = setOf(bands, kettlebell),
          workouts =
            listOf(
              workout("last-home")
                .copy(
                  checkin = Checkin(60, null, emptyList(), null, "home", setOf(bands)),
                ),
            ),
        )
    }
}
