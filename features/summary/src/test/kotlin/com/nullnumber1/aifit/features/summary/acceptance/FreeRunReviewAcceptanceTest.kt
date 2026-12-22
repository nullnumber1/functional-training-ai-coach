package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Acceptance tests of #622 on the connected screen: the user opens the run row, edits it and saves.
 * The assertions read what reaches the storage.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FreeRunReviewAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `changing the time keeps the extracted distance`() {
    val debrief = openReview(RUN_FACT_ONLY)

    openRunEditor()
    compose.onNodeWithTag(ReviewEditors.DISTANCE).assertTextContains("5000")
    compose.onNodeWithTag(ReviewEditors.TIME).assertTextContains("25:00")
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("26:00")
    saveEditor()
    saveDebrief()

    assertEquals(run(distanceM = 5_000.0, timeSec = 1_560), debrief.storedRun())
    // Saving the review is local: it must work without a connection.
    assertEquals(1, debrief.requests)
  }

  @Test
  fun `an answer with a set fact and a run fact is reviewed and edited as one run`() {
    val debrief = openReview(SET_AND_RUN_FACT)

    openRunEditor()
    compose.onNodeWithTag(ReviewEditors.DISTANCE).assertTextContains("5000")
    compose.onNodeWithTag(ReviewEditors.DISTANCE).performTextReplacement("5200")
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("26:00")
    saveEditor()
    saveDebrief()

    assertEquals(run(distanceM = 5_200.0, timeSec = 1_560), debrief.storedRun())
  }

  @Test
  fun `distance and time can be entered when nothing was extracted`() {
    val debrief = openReview(NO_FACTS)

    openRunEditor()
    compose.onNodeWithTag(ReviewEditors.DISTANCE).performTextReplacement("5000")
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("25:00")
    saveEditor()
    saveDebrief()

    assertEquals(run(distanceM = 5_000.0, timeSec = 1_500), debrief.storedRun())
  }

  @Test
  fun `leaving the editor with Back keeps the extracted run`() {
    val debrief = openReview(SET_AND_RUN_FACT)

    openRunEditor()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("26:00")
    pressBack()
    compose.waitForIdle()
    compose.onNodeWithTag(ReviewEditors.SAVE).assertDoesNotExist()
    saveDebrief()

    assertEquals(run(distanceM = 5_000.0, timeSec = 1_500), debrief.storedRun())
  }

  private fun openReview(answer: String): FreeRunDebrief {
    val debrief = FreeRunDebrief(appScope, answer)
    compose.setContent { AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } } }
    compose.waitForIdle()
    compose.runOnIdle { debrief.describeRun() }
    compose.waitForIdle()
    return debrief
  }

  private fun openRunEditor() {
    compose.onNodeWithTag("summary-review-row-$RUN_ROW").performScrollTo().performClick()
    compose.waitForIdle()
  }

  private fun saveEditor() {
    compose.onNodeWithTag(ReviewEditors.SAVE).performScrollTo().performClick()
    compose.waitForIdle()
  }

  private fun saveDebrief() {
    val label =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.summary_save)
    compose.onNodeWithText(label).performClick()
    compose.waitForIdle()
  }

  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the editor is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the editor has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
  }

  private fun FreeRunDebrief.storedRun(): SetLog {
    assertTrue(stored.isNotEmpty(), "the review was not saved")
    return stored.single().setLogs.single()
  }

  private fun run(distanceM: Double, timeSec: Int) =
    SetLog(0, 0, 0, null, null, timeSec, true, distanceM)
}
