package com.nullnumber1.aifit.features.catalog.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailScreen
import com.nullnumber1.aifit.features.catalog.detail.sampleDetailContent
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #655 on exercise detail: the collapsed header and the edge below it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h640dp-xxhdpi")
class ExerciseDetailHeaderEdgeAcceptanceTest {
  @get:Rule(order = 0) val motion = NoEntranceMotion()

  @get:Rule(order = 1) val compose = createComposeRule()

  private val stage =
    HeaderEdgeStage(compose) { ExerciseDetailScreen(longExercise, onBack = {}, onRetry = {}) }

  @Test
  fun `content cut by the header fades into the background`() {
    stage.open()
    stage.scrollTo(TARGET)

    stage.assertTopFadesInEveryTheme()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `content cut by the header fades at font scale two`() {
    stage.open()
    stage.scrollTo(TARGET)

    stage.assertTopFadesInEveryTheme()
  }

  @Test
  fun `the collapsed header has the background of the screen`() {
    stage.open()
    stage.scrollTo(TARGET)

    stage.assertHeaderHasTheScreenBackgroundInEveryTheme()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the collapsed header has the background of the screen at font scale two`() {
    stage.open()
    stage.scrollTo(TARGET)

    stage.assertHeaderHasTheScreenBackgroundInEveryTheme()
  }

  @Test
  fun `the top edge has no fade at the start`() {
    stage.open()

    stage.assertNoTopFade()
  }

  @Test
  fun `the top fade goes when the content is back at its start`() {
    stage.open()
    stage.scrollTo(TARGET)
    stage.assertTopFadesInEveryTheme()

    stage.scrollToStart()

    stage.assertNoTopFade()
  }

  /** Enough steps to scroll the second one under the header. */
  private val longExercise =
    sampleDetailContent.copy(
      exercise =
        sampleDetailContent.exercise.copy(
          instructions = List(30) { "Synthetic step number ${it + 1}." },
        ),
    )

  private companion object {
    const val TARGET = "Synthetic step number 2."
  }
}
