package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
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
    assertTrue(state.places.isEmpty())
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
    assertTrue(reduce(onStep(OnboardingStep.Frequency), OnboardingEvent.Frequency(7)).canContinue)
    assertFalse(reduce(onStep(OnboardingStep.Frequency), OnboardingEvent.Frequency(8)).canContinue)
    assertFalse(OnboardingUiState(step = OnboardingStep.Frequency).canContinue)
  }

  @Test
  fun `places gate Continue and edits stay inside one place`() {
    val initial = onStep(OnboardingStep.Places)
    assertFalse(initial.canContinue)
    val added = reduce(initial, OnboardingEvent.AddPlace)
    val id = added.places.single().id
    val named = reduce(added, OnboardingEvent.PlaceName(id, "Apartment"))
    val home = reduce(named, OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
    val kettlebell = EquipmentRef.BuiltIn(com.nullnumber1.aifit.core.model.Equipment.Kettlebell)
    val withItem = reduce(home, OnboardingEvent.PlaceEquipmentAdded(id, kettlebell))
    val changed =
      reduce(
        withItem,
        OnboardingEvent.PlaceEquipmentStatus(id, kettlebell, EquipmentStatus.Available),
      )

    assertTrue(named.canContinue)
    assertEquals(PlaceType.Home, withItem.places.single().type)
    assertEquals(EquipmentStatus.Unverified, withItem.places.single().inventory[kettlebell])
    assertEquals(EquipmentStatus.Available, changed.places.single().inventory[kettlebell])
    assertFalse(added.places.single().name.isNotBlank())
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
    val places = reduce(frequency, OnboardingEvent.Next)
    val added = reduce(places, OnboardingEvent.AddPlace)
    val named = reduce(added, OnboardingEvent.PlaceName(added.places.single().id, "Home"))
    val coach = reduce(named, OnboardingEvent.Next)

    assertEquals(OnboardingStep.Frequency, frequency.step)
    assertEquals(OnboardingStep.Places, places.step)
    assertEquals(OnboardingStep.Coach, coach.step)
    val blank = OnboardingUiState()
    assertSame(coach, reduce(coach, OnboardingEvent.Next))
    assertSame(blank, reduce(blank, OnboardingEvent.Next))
  }

  @Test
  fun `Back returns step by step and stops at the start`() {
    val coach = onStep(OnboardingStep.Coach)
    val places = reduce(coach, OnboardingEvent.Back)
    val frequency = reduce(places, OnboardingEvent.Back)
    val about = reduce(frequency, OnboardingEvent.Back)

    assertEquals(OnboardingStep.Places, places.step)
    assertEquals(OnboardingStep.Frequency, frequency.step)
    assertEquals(OnboardingStep.About, about.step)
    assertSame(about, reduce(about, OnboardingEvent.Back))
  }

  @Test
  fun `Continue is always available on Coach but gated on Places`() {
    assertFalse(onStep(OnboardingStep.Places).canContinue)
    assertTrue(onStep(OnboardingStep.Coach).canContinue)
  }

  @Test
  fun `reduce never mutates the incoming state`() {
    val state = onStep(OnboardingStep.Places)
    val next = reduce(state, OnboardingEvent.AddPlace)

    assertNotSame(state, next)
    assertTrue(state.places.isEmpty())
  }

  private fun onStep(step: OnboardingStep) =
    OnboardingUiState(step = step, seed = "seed", frequency = 2)
}
