package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreen
import com.nullnumber1.aifit.features.workout.run.ui.sampleRestState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val REST_PHONE = "w411dp-h891dp-xxhdpi"
private const val REST_NARROW = "w320dp-h891dp-xxhdpi"
private const val REST_LOW = "w891dp-h411dp-land-xxhdpi"
private const val PAUSED_EN = "Paused"
private const val PAUSED_RU = "Пауза"

/** Acceptance tests of #726, criterion 4: a paused rest between sets in every window. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$REST_PHONE")
class PausedRestBarLayoutAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `English phone`() = assertPausedRest(PAUSED_EN, labelFits = true)

  @Test
  @Config(fontScale = 2f)
  fun `English phone at double font`() = assertPausedRest(PAUSED_EN, labelFits = true)

  @Test
  @Config(qualifiers = "ru-$REST_PHONE")
  fun `Russian phone`() = assertPausedRest(PAUSED_RU, labelFits = true)

  @Test
  @Config(qualifiers = "ru-$REST_PHONE", fontScale = 2f)
  fun `Russian phone at double font`() = assertPausedRest(PAUSED_RU, labelFits = true)

  @Test
  @Config(qualifiers = "en-$REST_NARROW")
  fun `English narrow window`() = assertPausedRest(PAUSED_EN)

  @Test
  @Config(qualifiers = "en-$REST_NARROW", fontScale = 2f)
  fun `English narrow window at double font`() = assertPausedRest(PAUSED_EN)

  @Test
  @Config(qualifiers = "ru-$REST_NARROW")
  fun `Russian narrow window`() = assertPausedRest(PAUSED_RU)

  @Test
  @Config(qualifiers = "ru-$REST_NARROW", fontScale = 2f)
  fun `Russian narrow window at double font`() = assertPausedRest(PAUSED_RU)

  @Test
  @Config(qualifiers = "en-$REST_LOW")
  fun `English low window`() = assertPausedRest(PAUSED_EN)

  @Test
  @Config(qualifiers = "en-$REST_LOW", fontScale = 2f)
  fun `English low window at double font`() = assertPausedRest(PAUSED_EN)

  @Test
  @Config(qualifiers = "ru-$REST_LOW")
  fun `Russian low window`() = assertPausedRest(PAUSED_RU)

  @Test
  @Config(qualifiers = "ru-$REST_LOW", fontScale = 2f)
  fun `Russian low window at double font`() = assertPausedRest(PAUSED_RU)

  /** Without [labelFits] the bar may drop its label, but it never shows another one. */
  private fun assertPausedRest(paused: String, labelFits: Boolean = false) {
    val resting = sampleRestState()
    val state = resting.copy(timer = resting.timer?.copy(paused = true))
    compose.setContent {
      AppTheme {
        Surface { WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {}) }
      }
    }
    compose.waitForIdle()

    val bar = RestBarReader(compose)
    val spoken = bar.spoken()
    assertTrue(spoken.contains(paused, ignoreCase = true), "no '$paused' in '$spoken'")
    val skip = if (paused == PAUSED_RU) "Пропустить отдых" else "Skip rest"
    val labels = bar.labels(skip)
    if (labelFits || labels.isNotEmpty()) assertEquals(listOf(paused), labels, "labels of the bar")
    compose.assertLayoutInvariants(compose.onRoot())
  }
}
