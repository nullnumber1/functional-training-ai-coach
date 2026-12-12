package com.nullnumber1.aifit.features.settings.vm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import kotlin.test.Test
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The pool search must use the labels the user can read, in every supported locale. */
@RunWith(RobolectricTestRunner::class)
class SettingsPlacesSearchTest {
  private val dispatcher = StandardTestDispatcher()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  @Config(sdk = [35], qualifiers = "ru")
  fun `russian search finds a built-in item by its visible name`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      val context = ApplicationProvider.getApplicationContext<Context>()
      vm.onEvent(
        SettingsEvent.EquipmentLabels(
          Equipment.entries
            .filter { it != Equipment.Bodyweight }
            .associate { EquipmentRef.BuiltIn(it) to context.getString(it.labelRes()) },
        ),
      )

      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Carried))
      vm.onEvent(SettingsEvent.PickerQuery("гантел"))
      advanceUntilIdle()

      assertTrue(
        (vm.state.value as Ready).pickerResults.any {
          it.ref == EquipmentRef.BuiltIn(Equipment.Dumbbell)
        },
      )
    }

  @Test
  fun `multiword query finds items whose labels contain spaces`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()
      vm.onEvent(
        SettingsEvent.EquipmentLabels(
          mapOf(
            EquipmentRef.BuiltIn(Equipment.PullUpBar) to "Pull up bar",
            EquipmentRef.BuiltIn(Equipment.SkiErg) to "Ski erg",
          ),
        ),
      )

      vm.onEvent(SettingsEvent.OpenPicker(PickerTarget.Carried))
      vm.onEvent(SettingsEvent.PickerQuery("pull up bar"))
      advanceUntilIdle()
      assertTrue(
        (vm.state.value as Ready).pickerResults.any {
          it.ref == EquipmentRef.BuiltIn(Equipment.PullUpBar)
        },
      )

      vm.onEvent(SettingsEvent.PickerQuery("ski erg"))
      advanceUntilIdle()
      assertTrue(
        (vm.state.value as Ready).pickerResults.any {
          it.ref == EquipmentRef.BuiltIn(Equipment.SkiErg)
        },
      )
    }

  private fun viewModel(): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    return SettingsViewModel(
      deps,
      deps.profile,
      deps,
      deps.backup,
      ai,
      ai,
      SettingsPreviewDocumentIo(),
      Clock.System,
      ZoneId.of("UTC"),
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
    )
  }
}
