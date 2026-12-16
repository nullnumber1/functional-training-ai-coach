package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.vm.FakeCatalog
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryDetailRoute
import com.nullnumber1.aifit.features.history.vm.HistoryDetailViewModel
import com.nullnumber1.aifit.features.history.vm.completedWorkout
import com.nullnumber1.aifit.features.history.vm.historyZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryDetailTechniqueTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `tapping a catalog exercise opens its technique`() {
    showDetail()

    val row = compose.onNodeWithTag("$HISTORY_EXERCISE_TAG:0:0")
    row.assert(hasClickAction())
    assertEquals(Role.Button, row.fetchSemanticsNode().config[SemanticsProperties.Role])
    assertEquals(
      label(CoreR.string.technique_open, "Back squat"),
      row.fetchSemanticsNode().config[SemanticsActions.OnClick].label,
    )

    row.performScrollTo().performClick()
    compose.waitForIdle()

    val sheet = compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG)
    sheet.assertIsDisplayed()
    assertTrue("Back squat" in sheetTexts())
    assertTrue("3 sets, 5 reps" in sheetTexts())
    text(label(CoreR.string.technique_empty), 1)
  }

  @Test
  fun `tapping a suggested exercise opens a sheet with its own name and coach note`() {
    showDetail()

    compose.onNodeWithTag("$HISTORY_EXERCISE_TAG:1:0").performScrollTo().performClick()
    compose.waitForIdle()

    val sheet = compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG)
    sheet.assertIsDisplayed()
    assertTrue("Burpee" in sheetTexts())
    assertTrue("Synthetic" in sheetTexts())
    text(label(CoreR.string.technique_empty), 0)
  }

  private fun showDetail() {
    val viewModel =
      HistoryDetailViewModel(
        completedWorkout.id,
        FakeWorkouts(listOf(completedWorkout)),
        FakeCatalog(),
        historyZone,
      )
    compose.setContent { AppTheme { Surface { HistoryDetailRoute(viewModel, {}) } } }
    compose.waitForIdle()
  }

  private fun sheetTexts(): List<String> =
    compose
      .onNodeWithTag(TECHNIQUE_SCROLL_TAG)
      .fetchSemanticsNode()
      .children
      .flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() } }
      .map { it.text }

  private fun text(value: String, count: Int) {
    compose.onAllNodesWithText(value).assertCountEquals(count)
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
