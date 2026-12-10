package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.features.onboarding.OnboardingReducer.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OnboardingReducerTest {

  @Test
  fun `default state starts on About and cannot continue`() {
    val state = OnboardingUiState()

    assertEquals(OnboardingStep.About, state.step)
    assertEquals("", state.seed)
    assertEquals(null, state.frequency)
    assertEquals(emptyMap<Equipment, EquipmentStatus>(), state.equipment)
    assertEquals(ConnectionCheckUi.Idle, state.connection)
    assertFalse(state.keyVisible)
    assertFalse(state.canContinue)
    assertFalse(state.aiReady)
  }

  @Test
  fun `seed and frequency are editable and gate Continue`() {
    val seeded = reduce(OnboardingUiState(), OnboardingEvent.Seed("my goals"))
    val frequency = reduce(onStep(OnboardingStep.Frequency), OnboardingEvent.Frequency(3))

    assertEquals("my goals", seeded.seed)
    assertTrue(seeded.canContinue)
    assertFalse(reduce(seeded, OnboardingEvent.Seed("  ")).canContinue)
    assertEquals(3, frequency.frequency)
    assertTrue(frequency.canContinue)
    assertFalse(OnboardingUiState(step = OnboardingStep.Frequency).canContinue)
  }

  @Test
  fun `equipment status is stored per item and can be changed`() {
    val initial = onStep(OnboardingStep.Equipment)
    val selected =
      reduce(initial, OnboardingEvent.EquipmentStatus(Equipment.Barbell, EquipmentStatus.Available))
    val changed =
      reduce(selected, OnboardingEvent.EquipmentStatus(Equipment.Barbell, EquipmentStatus.Missing))
    val added =
      reduce(changed, OnboardingEvent.EquipmentStatus(Equipment.Rings, EquipmentStatus.Unverified))

    assertEquals(EquipmentStatus.Available, selected.equipment[Equipment.Barbell])
    assertEquals(EquipmentStatus.Missing, changed.equipment[Equipment.Barbell])
    assertEquals(EquipmentStatus.Unverified, added.equipment[Equipment.Rings])
    assertTrue(added.canContinue)
  }

  @Test
  fun `AI is ready only with all three coach fields`() {
    val url = reduce(OnboardingUiState(), OnboardingEvent.BaseUrl("https://provider.invalid/v1"))
    val model = reduce(url, OnboardingEvent.Model("model-1"))
    val key = reduce(model, OnboardingEvent.ApiKey("synthetic-key"))

    assertFalse(url.aiReady)
    assertFalse(model.aiReady)
    assertTrue(key.aiReady)
    assertFalse(OnboardingUiState(model = "model-1", apiKey = "synthetic-key").aiReady)
    assertFalse(reduce(key, OnboardingEvent.Model(" ")).aiReady)
  }

  @Test
  fun `base url field reports the shared validation error while typing`() {
    assertEquals(
      OnboardingBaseUrlError.Empty,
      reduce(OnboardingUiState(), OnboardingEvent.BaseUrl(" ")).baseUrlError,
    )
    assertEquals(
      OnboardingBaseUrlError.NotHttps,
      reduce(OnboardingUiState(), OnboardingEvent.BaseUrl("http://provider.invalid/v1"))
        .baseUrlError,
    )
    assertEquals(
      OnboardingBaseUrlError.Malformed,
      reduce(OnboardingUiState(), OnboardingEvent.BaseUrl("https://")).baseUrlError,
    )
    assertNull(
      reduce(OnboardingUiState(), OnboardingEvent.BaseUrl("HTTPS://provider.invalid/v1"))
        .baseUrlError,
    )
  }

  @Test
  fun `editing coach fields resets the check but unrelated events keep it`() {
    val failed =
      OnboardingUiState(connection = ConnectionCheckUi.Failed(ConnectionFailure.Unauthorized))

    assertEquals(ConnectionCheckUi.Idle, reduce(failed, OnboardingEvent.BaseUrl("url")).connection)
    assertEquals(ConnectionCheckUi.Idle, reduce(failed, OnboardingEvent.Model("model")).connection)
    assertEquals(ConnectionCheckUi.Idle, reduce(failed, OnboardingEvent.ApiKey("key")).connection)
    assertEquals(failed.connection, reduce(failed, OnboardingEvent.Seed("seed")).connection)
    assertEquals(failed.connection, reduce(failed, OnboardingEvent.ToggleKeyVisible).connection)
    assertEquals(failed.connection, reduce(failed, OnboardingEvent.Back).connection)
  }

  @Test
  fun `key visibility toggles both ways`() {
    val state = OnboardingUiState(keyVisible = false)
    val shown = reduce(state, OnboardingEvent.ToggleKeyVisible)
    val hidden = reduce(shown, OnboardingEvent.ToggleKeyVisible)

    assertTrue(shown.keyVisible)
    assertFalse(hidden.keyVisible)
    assertFalse(state.keyVisible)
  }

  @Test
  fun `Next advances one step at a time and stops at the end`() {
    val about = onStep(OnboardingStep.About)
    val frequency = reduce(about, OnboardingEvent.Next)
    val equipment = reduce(frequency, OnboardingEvent.Next)
    val coach = reduce(equipment, OnboardingEvent.Next)

    assertEquals(OnboardingStep.Frequency, frequency.step)
    assertEquals(OnboardingStep.Equipment, equipment.step)
    assertEquals(OnboardingStep.Coach, coach.step)
    val blank = OnboardingUiState()
    assertSame(coach, reduce(coach, OnboardingEvent.Next))
    assertSame(blank, reduce(blank, OnboardingEvent.Next))
  }

  @Test
  fun `Back returns step by step and stops at the start`() {
    val coach = onStep(OnboardingStep.Coach)
    val equipment = reduce(coach, OnboardingEvent.Back)
    val frequency = reduce(equipment, OnboardingEvent.Back)
    val about = reduce(frequency, OnboardingEvent.Back)

    assertEquals(OnboardingStep.Equipment, equipment.step)
    assertEquals(OnboardingStep.Frequency, frequency.step)
    assertEquals(OnboardingStep.About, about.step)
    assertSame(about, reduce(about, OnboardingEvent.Back))
  }

  @Test
  fun `Continue is always available on Equipment and Coach`() {
    assertTrue(onStep(OnboardingStep.Equipment).canContinue)
    assertTrue(onStep(OnboardingStep.Coach).canContinue)
  }

  @Test
  fun `reduce never mutates the incoming state`() {
    val state =
      OnboardingUiState(
        seed = "seed",
        equipment = mapOf(Equipment.Barbell to EquipmentStatus.Unverified),
      )
    val next =
      reduce(state, OnboardingEvent.EquipmentStatus(Equipment.Barbell, EquipmentStatus.Available))

    assertNotSame(state, next)
    assertEquals(EquipmentStatus.Unverified, state.equipment[Equipment.Barbell])
  }

  private fun onStep(step: OnboardingStep) =
    OnboardingUiState(step = step, seed = "seed", frequency = 2)
}
