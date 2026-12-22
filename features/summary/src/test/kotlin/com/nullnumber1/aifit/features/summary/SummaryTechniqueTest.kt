package com.nullnumber1.aifit.features.summary

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.technique.TECHNIQUE_SCROLL_TAG
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryTechniqueTest {

  @get:Rule val compose = createComposeRule()
  private val density = mutableStateOf(1f)

  @Test
  fun `tapping a review exercise title opens its technique`() {
    val row =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Back squat"),
        plan = ReviewValues(reps = 5),
        actual = ReviewValues(reps = 5),
        technique = TechniqueContent("Back squat", emptyList(), listOf("Brace your core.")),
      )
    showReview(listOf(row))

    val title = compose.onNodeWithTag("$SUMMARY_REVIEW_TITLE_TAG:s:0:0:0")
    assertEquals(Role.Button, title.fetchSemanticsNode().config[SemanticsProperties.Role])
    assertEquals(
      label(CoreR.string.technique_open, "Back squat"),
      title.fetchSemanticsNode().config[SemanticsActions.OnClick].label,
    )
    val actualHeight = title.fetchSemanticsNode().size.height
    assertTrue(
      actualHeight >= AppTheme.sizes.touchTarget.value * density.value - 1f,
      "title target is $actualHeight px at density ${density.value}, expected at least " +
        "${AppTheme.sizes.touchTarget.value * density.value} px",
    )
    text("Back squat", 1)

    title.performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    text("Back squat", 2)
    text("Brace your core.", 1)
  }

  @Test
  fun `a suggested exercise opens with its own name and coach note`() {
    val row =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Burpee"),
        plan = ReviewValues(reps = 5),
        actual = ReviewValues(reps = 5),
        technique = TechniqueContent("Burpee", emptyList(), emptyList()),
        note = "Synthetic",
      )
    showReview(listOf(row))

    compose.onNodeWithTag("$SUMMARY_REVIEW_TITLE_TAG:s:0:0:0").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    text("Burpee", 2)
    text("Synthetic", 1)
    text(label(CoreR.string.technique_empty), 0)
  }

  @Test
  fun `two positions sharing a name each keep a tappable title`() {
    showReview(
      listOf(
        ReviewRow(
          key = "s:0:0:0",
          title = ReviewTitle.Text("Back squat"),
          plan = ReviewValues(reps = 5),
          actual = ReviewValues(reps = 5),
          technique = TechniqueContent("Back squat", emptyList(), listOf("First technique.")),
        ),
        ReviewRow(
          key = "s:0:1:0",
          title = ReviewTitle.Text("Back squat"),
          plan = ReviewValues(reps = 3),
          actual = ReviewValues(reps = 3),
          technique = TechniqueContent("Back squat", emptyList(), listOf("Second technique.")),
        ),
      ),
    )

    compose.onNodeWithTag("$SUMMARY_REVIEW_TITLE_TAG:s:0:0:0").assertExists()
    compose.onNodeWithTag("$SUMMARY_REVIEW_TITLE_TAG:s:0:1:0").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(TECHNIQUE_SCROLL_TAG).assertIsDisplayed()
    text("Second technique.", 1)
    text("First technique.", 0)
  }

  @Test
  fun `the title of the row editor opens the technique and keeps the editor`() {
    val opened = mutableListOf<TechniqueSheetTarget>()
    val technique = TechniqueContent("Back squat", emptyList(), listOf("Brace your core."))
    val row =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Back squat"),
        plan = ReviewValues(reps = 5),
        actual = ReviewValues(reps = 5),
        technique = technique,
        note = "Synthetic",
      )
    compose.setContent {
      AppTheme { Surface { ReviewEditorBody(row, {}, onTechniqueClick = { opened += it }) } }
    }

    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf("Back squat"))
    compose.onNodeWithText("Back squat").performClick()

    assertEquals(listOf(TechniqueSheetTarget(technique, note = "Synthetic")), opened)
    compose.onNodeWithTag(ReviewEditors.SAVE).assertExists()
  }

  private fun showReview(rows: List<ReviewRow>) {
    compose.setContent {
      AppTheme {
        Surface {
          val localDensity = LocalDensity.current
          LaunchedEffect(Unit) { density.value = localDensity.density }
          var technique by remember { mutableStateOf<TechniqueSheetTarget?>(null) }
          SummaryScreen(
            state = SummaryUiState(workoutTitle = "Morning strength", effort = 7),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = DebriefUiState.Review(rows),
            debriefCallbacks =
              DebriefCallbacks(
                onContinue = {},
                onAnswer = {},
                onSend = {},
                onEnough = {},
                onKgChanged = { _, _ -> },
                onRowEdited = { _, _ -> },
                onRetry = {},
                onSaveWithoutDetails = {},
                onSave = {},
                onDictate = {},
                onExerciseClick = { technique = it },
              ),
          )
          TechniqueSheetHost(target = technique, onDismiss = { technique = null })
        }
      }
    }
    compose.waitForIdle()
  }

  private fun text(value: String, count: Int) {
    compose.onAllNodesWithText(value).assertCountEquals(count)
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
