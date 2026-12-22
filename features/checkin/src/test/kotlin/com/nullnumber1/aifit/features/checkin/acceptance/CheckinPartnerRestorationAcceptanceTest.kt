package com.nullnumber1.aifit.features.checkin.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * #700: the partner choice is part of the check-in draft, so it survives process death like the
 * other fields and reaches the generated request.
 */
class CheckinPartnerRestorationAcceptanceTest {

  private val dispatcher = StandardTestDispatcher()
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `the partner choice survives a recreated view model and reaches the request`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(generator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val generator = recordingGenerator(GenerationOutcome.Generated("w1"))
      val second = CheckinViewModel(generator, savedState = snapshot(handle))
      runCurrent()

      assertTrue(second.state.value.form.withPartner)
      second.generate()
      advanceUntilIdle()
      assertTrue(checkNotNull(generator.calls.single()).withPartner)
    }

  @Test
  fun `turning the partner choice on and off again restores it as off`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(generator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      assertTrue(first.state.value.form.withPartner)
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      assertFalse(first.state.value.form.withPartner)

      val second = CheckinViewModel(generator(), savedState = snapshot(handle))
      runCurrent()

      assertFalse(second.state.value.form.withPartner)
    }

  @Test
  fun `an older saved state without the partner key restores it as off`() =
    runTest(dispatcher) {
      val older =
        SavedStateHandle(
          mapOf(
            "minutes" to CheckinUiState.SHORT_MINUTES,
            "energy" to 3,
            "soreAreas" to ArrayList(listOf(BodyArea.Neck.name)),
            "note" to "Older draft",
            "place" to "home",
            "carried" to ArrayList<String>(),
          ),
        )

      val generator = recordingGenerator(GenerationOutcome.Generated("w1"))
      val viewModel = CheckinViewModel(generator, savedState = older)
      runCurrent()

      val form = viewModel.state.value.form
      assertEquals(CheckinUiState.SHORT_MINUTES, form.minutes)
      assertEquals(3, form.energy)
      assertEquals("Older draft", form.note)
      assertFalse(form.withPartner)

      viewModel.generate()
      advanceUntilIdle()
      assertFalse(checkNotNull(generator.calls.single()).withPartner)
    }

  @Test
  fun `the partner choice survives two process deaths in a row`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(generator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val secondHandle = snapshot(handle)
      val second = CheckinViewModel(generator(), savedState = secondHandle)
      runCurrent()
      assertTrue(second.state.value.form.withPartner)

      val third = CheckinViewModel(generator(), savedState = snapshot(secondHandle))
      runCurrent()
      assertTrue(third.state.value.form.withPartner)
    }

  @Test
  fun `the choice is kept after a failed generation and the next request contains it`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val failing = FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()))
      val first = CheckinViewModel(failing, savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      first.generate()
      advanceUntilIdle()
      assertEquals(GenerationErrorKind.Offline, first.state.value.error)

      val generator = recordingGenerator(GenerationOutcome.Generated("w1"))
      val second = CheckinViewModel(generator, savedState = snapshot(handle))
      runCurrent()

      assertTrue(second.state.value.form.withPartner)
      second.generate()
      advanceUntilIdle()
      assertTrue(checkNotNull(generator.calls.single()).withPartner)
    }

  @Test
  fun `two taps leave the partner choice as it was and that value is restored`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(generator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      assertTrue(first.state.value.form.withPartner)

      val second = CheckinViewModel(generator(), savedState = snapshot(handle))
      runCurrent()

      assertTrue(second.state.value.form.withPartner)
    }

  @Test
  fun `opening the check-in again starts from a new form`() =
    runTest(dispatcher) {
      val first = CheckinViewModel(FakeGenerator(), savedState = SavedStateHandle())
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      // Back drops the screen's handle; opening it again creates a new one.
      val second = CheckinViewModel(FakeGenerator(), savedState = SavedStateHandle())
      runCurrent()

      assertEquals(CheckinUiState(), second.state.value.form)
    }

  @Test
  fun `a deleted place falls back to the default and keeps the partner choice`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first =
        CheckinViewModel(
          generator(places = listOf(home(), studio())),
          savedState = handle,
        )
      runCurrent()
      first.onEvent(CheckinReducer.Event.PlaceSelected("studio"))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val afterDeletion = generator(places = listOf(home()))
      val second = CheckinViewModel(afterDeletion, savedState = snapshot(handle))
      runCurrent()

      assertEquals("home", second.state.value.form.selectedPlaceId)
      assertTrue(second.state.value.form.withPartner)
    }

  @Test
  fun `the guard covers every field of the form`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(generator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.EnergySelected(4))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.Knees))
      first.onEvent(CheckinReducer.Event.NoteChanged("Rack is busy"))
      first.onEvent(CheckinReducer.Event.PlaceSelected("studio"))
      first.onEvent(CheckinReducer.Event.CarriedToggled(kettlebell))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val second = CheckinViewModel(generator(), savedState = snapshot(handle))
      runCurrent()

      val filled = first.state.value.form
      val defaults = CheckinUiState()
      formFields()
        .filterNot { it.name in rebuiltFromOptions }
        .forEach { field ->
          assertNotEquals(
            field.get(defaults),
            field.get(filled),
            "the guard does not exercise ${field.name}",
          )
        }
      assertEquals(filled, second.state.value.form)
    }

  /**
   * Fields the screen derives from the options read or from the generation surface, not from the
   * saved draft. A new field of the form must be either saved or listed here.
   */
  private val rebuiltFromOptions =
    setOf(
      "places",
      "carriedPool",
      "customNames",
      "lastCarried",
      "optionsFailed",
      "optionsLoading",
    )

  private fun formFields(): List<Field> =
    CheckinUiState::class
      .java
      .declaredFields
      .filterNot { Modifier.isStatic(it.modifiers) }
      .onEach { it.isAccessible = true }

  private fun generator(places: List<Place> = listOf(home(), studio())) =
    FakeGenerator().apply {
      options = CheckinOptions(places = places, carriedPool = setOf(kettlebell))
    }

  private fun recordingGenerator(vararg outcomes: GenerationOutcome) =
    FakeGenerator(*outcomes).apply {
      options = CheckinOptions(places = listOf(home(), studio()), carriedPool = setOf(kettlebell))
    }

  private fun home() = Place("home", "Home", PlaceType.Home)

  private fun studio() = Place("studio", "Studio", PlaceType.Home)

  /** Process death keeps only the bundle-backed values of the handle. */
  private fun snapshot(handle: SavedStateHandle): SavedStateHandle =
    SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
}
