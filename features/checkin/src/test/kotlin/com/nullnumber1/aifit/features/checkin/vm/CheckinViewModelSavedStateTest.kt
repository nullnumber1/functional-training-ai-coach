package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * A double tap on "With a partner" and process death (#700). The other cases and the guard over all
 * fields of the form are in `CheckinPartnerRestorationAcceptanceTest`.
 */
class CheckinViewModelSavedStateTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `two taps on the partner choice that is off leave it off`() =
    runTest(dispatcher) { assertDoubleTapKeeps(false) }

  @Test
  fun `two taps on the partner choice that is on leave it on`() =
    runTest(dispatcher) { assertDoubleTapKeeps(true) }

  private fun TestScope.assertDoubleTapKeeps(initial: Boolean) {
    val handle = SavedStateHandle()
    val first = CheckinViewModel(FakeGenerator(), savedState = handle)
    runCurrent()
    first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
    if (initial) first.onEvent(CheckinReducer.Event.PartnerToggled)
    assertEquals(initial, first.state.value.form.withPartner, "before the taps")

    first.onEvent(CheckinReducer.Event.PartnerToggled)
    assertEquals(!initial, first.state.value.form.withPartner, "after the first tap")
    first.onEvent(CheckinReducer.Event.PartnerToggled)
    assertEquals(initial, first.state.value.form.withPartner, "after the second tap")

    // Process death keeps only the values of the handle.
    val saved = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
    val generator = FakeGenerator(GenerationOutcome.Generated("w1"))
    val second = CheckinViewModel(generator, savedState = saved)
    runCurrent()
    assertEquals(initial, second.state.value.form.withPartner, "after the restoration")
    second.generate()
    advanceUntilIdle()
    assertEquals(initial, checkNotNull(generator.calls.single()).withPartner, "in the request")
  }
}
