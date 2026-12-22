package com.nullnumber1.aifit.features.checkin.vm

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

/** The partner choice is part of the check-in draft and must survive process death. */
class CheckinViewModelSavedStateTest {

  private val dispatcher = StandardTestDispatcher()
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `partner choice is restored and reaches the generated request`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(optionsGenerator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val generator = optionsGenerator(GenerationOutcome.Generated("w1"))
      val second = CheckinViewModel(generator, savedState = snapshot(handle))
      runCurrent()
      assertTrue(second.state.value.form.withPartner)
      second.generate()
      advanceUntilIdle()
      assertTrue(checkNotNull(generator.calls.single()).withPartner)
    }

  @Test
  fun `older saved state without the partner key restores as off`() =
    runTest(dispatcher) {
      val older =
        SavedStateHandle(
          mapOf(
            "minutes" to CheckinUiState.SHORT_MINUTES,
            "note" to "Older draft",
            "carried" to ArrayList<String>(),
          ),
        )
      val viewModel = CheckinViewModel(optionsGenerator(), savedState = older)
      runCurrent()
      assertFalse(viewModel.state.value.form.withPartner)
    }

  @Test
  fun `a failed generation keeps the partner choice for the next process`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val failing = optionsGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()))
      val first = CheckinViewModel(failing, savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.PartnerToggled)
      first.generate()
      advanceUntilIdle()
      assertEquals(GenerationErrorKind.Offline, first.state.value.error)

      val generator = optionsGenerator(GenerationOutcome.Generated("w1"))
      val second = CheckinViewModel(generator, savedState = snapshot(handle))
      runCurrent()
      assertTrue(second.state.value.form.withPartner)
      second.generate()
      advanceUntilIdle()
      assertTrue(checkNotNull(generator.calls.single()).withPartner)
    }

  @Test
  fun `a deleted saved place falls back to the default and keeps the partner choice`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(optionsGenerator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.PlaceSelected("studio"))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val second =
        CheckinViewModel(
          optionsGenerator().apply {
            options = syntheticOptions(Place("home", "Home", PlaceType.Home))
          },
          savedState = snapshot(handle),
        )
      runCurrent()
      assertEquals("home", second.state.value.form.selectedPlaceId)
      assertTrue(second.state.value.form.withPartner)
    }

  /** Fails when a new field of [CheckinUiState] is not exercised or not saved in the draft. */
  @Test
  fun `every editable field of the form survives a recreated view model`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(optionsGenerator(), savedState = handle)
      runCurrent()
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.EnergySelected(4))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.Knees))
      first.onEvent(CheckinReducer.Event.NoteChanged("Rack is busy"))
      first.onEvent(CheckinReducer.Event.PlaceSelected("studio"))
      first.onEvent(CheckinReducer.Event.CarriedToggled(kettlebell))
      first.onEvent(CheckinReducer.Event.PartnerToggled)

      val second = CheckinViewModel(optionsGenerator(), savedState = snapshot(handle))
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

  /** Fields derived from the options read, not from the saved draft. */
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

  private fun syntheticOptions(vararg places: Place) =
    CheckinOptions(
      places = places.toList().ifEmpty { listOf(home(), studio()) },
      carriedPool = setOf(kettlebell),
    )

  private fun optionsGenerator(vararg results: GenerationOutcome) =
    FakeGenerator(*results).apply { options = syntheticOptions() }

  private fun home() = Place("home", "Home", PlaceType.Home)

  private fun studio() = Place("studio", "Studio", PlaceType.Home)

  private fun snapshot(handle: SavedStateHandle): SavedStateHandle =
    SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
}
