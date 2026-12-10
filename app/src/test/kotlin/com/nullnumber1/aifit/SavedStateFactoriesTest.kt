package com.nullnumber1.aifit

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SAVED_STATE_REGISTRY_OWNER_KEY
import androidx.lifecycle.VIEW_MODEL_STORE_OWNER_KEY
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.enableSavedStateHandles
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import dev.zacsweers.metro.createGraphFactory
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Process death through the factories the navigation host uses: input written before the process is
 * killed comes back in a ViewModel built by the same factory from the restored registry.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SavedStateFactoriesTest {
  private val application: Application = ApplicationProvider.getApplicationContext()
  private val graph = createGraphFactory<AppGraph.Factory>().create(application)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `onboarding input survives process death through the host factory`() = runBlocking {
    val factory = onboardingViewModelFactory(graph, seed = "default seed")
    val before = ScreenOwner(restored = null)
    val first = before.create(OnboardingViewModel::class, factory)
    // Input is ignored until the stored profile is read.
    withTimeout(5.seconds) { first.state.first { !it.loading } }
    first.onEvent(OnboardingEvent.Seed("typed before the kill"))
    first.onEvent(OnboardingEvent.Model("typed-model"))

    val after = ScreenOwner(restored = before.saveAndKill())
    val second = after.create(OnboardingViewModel::class, factory)

    val form = withTimeout(5.seconds) { second.state.first { it.form.model == "typed-model" }.form }
    assertEquals("typed before the kill", form.seed)
  }

  @Test
  fun `preview feedback survives process death through the host factory`() = runBlocking {
    val id =
      graph.workouts.createGenerated(
        plan =
          WorkoutPlan(title = "Saved", rationale = "", estimatedMinutes = 30, blocks = emptyList()),
        checkin = null,
        promptVersion = 1,
        at = Clock.System.now(),
      )
    val factory = workoutPreviewViewModelFactory(graph, id)
    val before = ScreenOwner(restored = null)
    before.create(WorkoutPreviewViewModel::class, factory).onFeedbackChange("less pressing")

    val after = ScreenOwner(restored = before.saveAndKill())
    val second = after.create(WorkoutPreviewViewModel::class, factory)

    val content =
      withTimeout(5.seconds) { second.state.filterIsInstance<PreviewUiState.Content>().first() }
    assertEquals("less pressing", content.feedback)
  }

  /**
   * A screen with its own saved-state registry: [saveAndKill] keeps only what the registry writes
   * to the bundle, as the system does for a killed process, and clears the ViewModels.
   */
  private class ScreenOwner(restored: Bundle?) : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry.createUnsafe(this)
    private val controller = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
      get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
      get() = controller.savedStateRegistry

    override val viewModelStore = ViewModelStore()

    init {
      controller.performAttach()
      enableSavedStateHandles()
      controller.performRestore(restored)
      lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun <T : ViewModel> create(type: KClass<T>, factory: ViewModelProvider.Factory): T {
      val extras =
        MutableCreationExtras().apply {
          set(SAVED_STATE_REGISTRY_OWNER_KEY, this@ScreenOwner)
          set(VIEW_MODEL_STORE_OWNER_KEY, this@ScreenOwner)
        }
      return ViewModelProvider.create(viewModelStore, factory, extras)[type]
    }

    fun saveAndKill(): Bundle {
      val bundle = Bundle()
      controller.performSave(bundle)
      lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
      viewModelStore.clear()
      return bundle
    }
  }
}
