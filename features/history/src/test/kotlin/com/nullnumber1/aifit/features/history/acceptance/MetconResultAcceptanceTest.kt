package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #710 for the result row of a stored metcon: the score follows the format of
 * the block. Every case renders the real detail screen with a stored result; nothing is asserted
 * about where the decision is made.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MetconResultAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a finished for time block shows its time and not zero rounds`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14)))

    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  @Test
  fun `a finished for time block shows its time in russian and not zero rounds`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14)))

    assertChip("14 с")
    assertChip("0 раундов", count = 0)
  }

  @Test
  fun `a finished for time block with rounds shows only the time`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 3, timeSec = 754)))

    assertChip("12 min")
    assertChip("34 s")
    assertChip("3 rounds", count = 0)
  }

  @Test
  fun `a capped for time block without rounds shows only the cap badge`() {
    show(
      metconDetail(
        BlockFormat.ForTime,
        metconResult(rounds = 0, timeSec = 600, cappedOut = true),
      ),
    )

    text("Capped")
    assertChip("0 rounds", count = 0)
    assertChip("10 min", count = 0)
  }

  @Test
  fun `a capped for time block with rounds shows the rounds and the cap badge`() {
    show(
      metconDetail(
        BlockFormat.ForTime,
        metconResult(rounds = 4, timeSec = 300, cappedOut = true),
      ),
    )

    assertChip("4 rounds")
    text("Capped")
    assertChip("5 min", count = 0)
  }

  @Test
  fun `a for time block without a time shows its rounds and extra reps`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 2, extraReps = 5)))

    assertChip("2 rounds")
    assertChip("5 reps")
  }

  @Test
  fun `a for time block without any value has no result row`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 0)))

    assertEquals(0, resultRows())
  }

  @Test
  fun `an amrap keeps zero rounds as a real result`() {
    show(metconDetail(BlockFormat.Amrap, metconResult(rounds = 0, timeSec = 300)))

    assertChip("0 rounds")
  }

  @Test
  fun `an amrap shows rounds and extra reps instead of the time`() {
    show(metconDetail(BlockFormat.Amrap, metconResult(rounds = 5, extraReps = 3, timeSec = 300)))

    assertChip("5 rounds")
    assertChip("3 reps")
    assertChip("5 min", count = 0)
  }

  @Test fun `an emom keeps its rounds`() = assertFormatUnchanged(BlockFormat.Emom)

  @Test fun `intervals keep their rounds`() = assertFormatUnchanged(BlockFormat.Intervals)

  @Test fun `tabata keeps its rounds`() = assertFormatUnchanged(BlockFormat.Tabata)

  /** Break scenario 1: leaving the workout and opening it again shows the same result. */
  @Test
  fun `leaving the workout and opening it again keeps the result`() {
    var state by
      mutableStateOf<HistoryDetailUiState>(
        metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14)),
      )
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
    assertChip("14 s")

    compose.runOnIdle { state = HistoryDetailUiState.Loading }
    compose.waitForIdle()
    compose.runOnIdle {
      state = metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14))
    }
    compose.waitForIdle()

    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  /**
   * Break scenario 3: the extraction failed, so the workout stays completed with a pending debrief;
   * the result of the block is still shown.
   */
  @Test
  fun `a failed extraction keeps the debrief pending and shows the time`() {
    show(
      metconDetail(
        BlockFormat.ForTime,
        metconResult(rounds = 0, timeSec = 14),
        debriefPending = true,
        processError = true,
      ),
    )

    text(label(R.string.history_debrief_pending))
    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  /**
   * Break scenario 4: the stored result of a repeated finish is one result and it is shown once
   * with its time. Storing a single result on two taps belongs to the run layer, out of scope.
   */
  @Test
  fun `a stored result of a repeated finish is shown once with its time`() {
    show(metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14)))

    assertChip("14 s")
    assertChip("0 rounds", count = 0)
  }

  /** Break scenario 5: a debrief replaces the stored result; the row follows the same rule. */
  @Test
  fun `a replaced result is shown by the same rule`() {
    var state by
      mutableStateOf<HistoryDetailUiState>(
        metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 14)),
      )
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
    assertChip("14 s")

    compose.runOnIdle { state = metconDetail(BlockFormat.ForTime, metconResult(timeSec = 12)) }
    compose.waitForIdle()
    assertChip("12 s")
    assertChip("14 s", count = 0)

    compose.runOnIdle {
      state =
        metconDetail(
          BlockFormat.ForTime,
          metconResult(rounds = 4, timeSec = 300, cappedOut = true),
        )
    }
    compose.waitForIdle()
    assertChip("4 rounds")
    text("Capped")
    assertChip("5 min", count = 0)
  }

  private fun assertFormatUnchanged(format: BlockFormat) {
    show(metconDetail(format, metconResult(rounds = 2, extraReps = 1, timeSec = 90)))

    assertChip("2 rounds")
    assertChip("1 rep")
    assertChip("1 min", count = 0)
    assertChip("30 s", count = 0)
  }

  private fun show(state: HistoryDetailUiState) {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
  }

  private fun text(value: String, count: Int = 1) {
    compose.onAllNodesWithText(value).assertCountEquals(count)
  }

  /** Chips merge into their row, so count one value inside the richest matching node. */
  private fun chip(value: String): Int =
    compose.onAllNodesWithContentDescription(value).fetchSemanticsNodes().maxOfOrNull { node ->
      node.config[SemanticsProperties.ContentDescription].count { it == value }
    } ?: 0

  private fun assertChip(value: String, count: Int = 1) {
    assertEquals(count, chip(value), "chip \"$value\"")
  }

  private fun resultRows(): Int =
    compose.onAllNodesWithText(label(R.string.history_detail_result)).fetchSemanticsNodes().size

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
