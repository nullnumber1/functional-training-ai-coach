package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.HeaderRestoreHarness
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup.Companion.EN
import com.nullnumber1.aifit.core.ui.testing.HeaderSetup.Companion.RU
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A configuration change or a process restore leaves the preview header fully collapsed or fully
 * expanded, never between the two rows with both titles drawn (#514). The plan title is model text
 * and stays the same in every app language: the locale cases cover only the bar chrome.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewHeaderRestoreTest {

  @get:Rule val compose = createComposeRule()

  private val harness =
    HeaderRestoreHarness(compose, PreviewActionTags.APP_BAR, FOOTER) { _, loaded ->
      WorkoutPreviewScreen(
        if (loaded) content else PreviewUiState.Loading,
        {},
        {},
        { _, _ -> },
        {},
        {},
        { _, _ -> },
        rememberTextFieldState(),
        {},
        {},
        workoutId = ID,
      )
    }

  @Test
  fun `collapsed header stays collapsed when the font grows`() =
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(2f, EN), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the font shrinks`() =
    harness.restore(HeaderSetup(2f, EN), HeaderSetup(1f, EN), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the locale changes to Russian`() =
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(1f, RU), collapsed = true)

  @Test
  fun `collapsed header stays collapsed when the locale changes to English`() =
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(1f, EN), collapsed = true)

  @Test
  fun `expanded header stays expanded when the font grows`() =
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(2f, EN), collapsed = false)

  @Test
  fun `expanded header stays expanded when the font shrinks`() =
    harness.restore(HeaderSetup(2f, EN), HeaderSetup(1f, EN), collapsed = false)

  @Test
  fun `expanded header stays expanded when the locale changes to Russian`() =
    harness.restore(HeaderSetup(1f, EN), HeaderSetup(1f, RU), collapsed = false)

  @Test
  fun `expanded header stays expanded when the locale changes to English`() =
    harness.restore(HeaderSetup(1f, RU), HeaderSetup(1f, EN), collapsed = false)

  @Test
  fun `header collapsed over unscrolled content expands after a restore that starts loading`() =
    harness.restoreThroughLoading(HeaderSetup(1f, EN))

  private companion object {
    const val ID = "synthetic-workout"
    const val LAST_BLOCK = 20
    const val FOOTER = "Position $LAST_BLOCK"

    val content =
      PreviewUiState.Content(
        title = "Full body strength with goblet squats, kettlebell swings and a rowing finisher",
        rationale = "A short plan for the test.",
        estimatedMinutes = 45,
        blocks =
          (0..LAST_BLOCK).map { index ->
            BlockUi(
              index,
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                ItemUi(
                  0,
                  "Position $index",
                  Item("synthetic", null, 3, 8, null, null, null, null, null, null),
                  false,
                ),
              ),
              null,
              false,
              false,
            )
          },
        feedback = "",
        reworking = false,
        reworkError = null,
      )
  }
}
