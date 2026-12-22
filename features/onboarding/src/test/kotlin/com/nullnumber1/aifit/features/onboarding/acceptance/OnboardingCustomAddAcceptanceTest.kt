package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.onboarding.vm.PreviewAi
import com.nullnumber1.aifit.features.onboarding.vm.PreviewDeps
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPlaces
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPool
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** #700: a double tap on the custom item of the picker adds it once. */
class OnboardingCustomAddAcceptanceTest {

  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `two taps in one frame create one custom item`() =
    runTest(dispatcher) {
      val pool = PreviewPool()
      val viewModel = viewModel(pool)
      advanceUntilIdle()
      val placeId = viewModel.state.value.form.places.single().id

      viewModel.addCustomEquipment(placeId, "outdoor leg press")
      viewModel.addCustomEquipment(placeId, "outdoor leg press")
      advanceUntilIdle()

      assertEquals(1, pool.custom().size)
      assertEquals(1, viewModel.state.value.form.places.single().inventory.size)
    }

  private fun TestScope.viewModel(pool: PreviewPool) =
    OnboardingViewModel(
      defaultSeed = "Synthetic seed.",
      profile = PreviewDeps(Profile("synthetic seed", 2)),
      places = PreviewPlaces(listOf(Place("home", "Home", PlaceType.Home))),
      settings = PreviewDeps(),
      checker = PreviewAi(),
      clients = PreviewAi(),
      equipmentPool = pool,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedState = SavedStateHandle(),
      appScope = this,
    )
}
