package com.nullnumber1.aifit.features.workout.run.vm

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The run screen of a free run, and a workout of several blocks that shares its title (#634). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunFreeRunTitleTest {
  @get:Rule val compose = createComposeRule()

  private val runBlock =
    Block(
      BlockKind.Metcon,
      BlockFormat.ForTime,
      TimerSpec(null, null, null, null, null, null),
      listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
      null,
    )

  @Test
  fun `a workout of several blocks with the title Run is not a run session`() {
    val run = screenOf(runBlock, runBlock).run

    assertEquals(FREE_RUN_TITLE, run.title)
    assertFalse(run.isRunSession)
  }

  @Test fun english() = capture("run_free_run_en")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun englishDoubleFont() = capture("run_free_run_en_double_font")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russian() = capture("run_free_run_ru")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFont() = capture("run_free_run_ru_double_font")

  private fun capture(name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    val state = screenOf(runBlock)
    compose.setContent {
      AppTheme(theme.value) { WorkoutRunScreen(state, {}, {}, {}, {}, {}, {}, {}) }
    }
    for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
      theme.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
  }

  private fun screenOf(vararg blocks: Block): RunScreenState.Ready {
    val exercise =
      Exercise(
        id = ExerciseId("outdoor_run"),
        name = "Outdoor Run",
        pattern = MovementPattern.Locomotion,
        equipment = listOf(Equipment.RunningRoute),
      )
    val record =
      RunVmFixtures.record().copy(plan = WorkoutPlan(FREE_RUN_TITLE, "", 60, blocks.toList()))
    return buildRunData(record, listOf(exercise), emptyMap(), null, 0, 0, RunVmFixtures.ID).screen
      as RunScreenState.Ready
  }
}
