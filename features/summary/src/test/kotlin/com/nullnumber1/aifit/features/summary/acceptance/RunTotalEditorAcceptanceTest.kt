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
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** Acceptance tests of #658 on the connected screen: the total of a run is entered and edited. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunTotalEditorAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `the distance and time of a run without sets are entered and stored`() {
    val plan =
      plannedDose(sets = null, rounds = 6, format = BlockFormat.Intervals, distanceM = 400)
    val debrief = openReview(plan, NOTHING_EXTRACTED)

    openEditor(debrief)
    compose.onNodeWithTag(ReviewEditors.DISTANCE).performTextReplacement("2400")
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("12:00")
    compose.onNodeWithTag(ReviewEditors.SAVE).performScrollTo().performClick()
    compose.waitForIdle()
    saveDebrief()

    assertEquals(2_400.0, debrief.storedRun().distanceM)
    assertEquals(720, debrief.storedRun().timeSec)
  }

  @Test
  fun `leaving the editor with Back stores the extracted total`() {
    val debrief = openReview(plannedDose(sets = 4, distanceM = 400), INTERVALS_TOTAL)

    openEditor(debrief)
    compose.onNodeWithTag(ReviewEditors.DISTANCE).assertTextContains("1600")
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("9:00")
    pressBack()
    compose.waitForIdle()
    compose.onNodeWithTag(ReviewEditors.SAVE).assertDoesNotExist()
    saveDebrief()

    assertEquals(1_600.0, debrief.storedRun().distanceM)
    assertEquals(480, debrief.storedRun().timeSec)
  }

  private fun openReview(plan: WorkoutPlan, answer: String): RunTotalDebrief {
    val debrief = RunTotalDebrief(appScope, plan, answer)
    compose.setContent { AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } } }
    compose.waitForIdle()
    compose.runOnIdle { debrief.describe() }
    compose.waitForIdle()
    return debrief
  }

  private fun openEditor(debrief: RunTotalDebrief) {
    val key = compose.runOnIdle { debrief.runRow().key }
    compose.onNodeWithTag("summary-review-row-$key").performScrollTo().performClick()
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
}
