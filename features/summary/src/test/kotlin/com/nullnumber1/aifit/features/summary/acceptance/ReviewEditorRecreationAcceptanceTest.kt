package com.nullnumber1.aifit.features.summary.acceptance

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.vm.SummaryRoute
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Acceptance tests of #665 on the connected screen: the value editor of the review survives a
 * recreation of the activity. The activity is really recreated, because the editor lives in a
 * window of its own and saves its state through the activity, not through the screen around it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewEditorRecreationAcceptanceTest {
  @get:Rule val compose = createEmptyComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private lateinit var scenario: ActivityScenario<ComponentActivity>

  @Before
  fun setUp() {
    scenario = ActivityScenario.launch(ComponentActivity::class.java)
  }

  @After
  fun tearDown() {
    scenario.close()
    appScope.cancel()
  }

  @Test
  fun `the editor of a set and its typed values survive a recreation`() {
    val debrief = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.KG, "62.5")
    type(ReviewEditors.REPS, "6")

    recreate(debrief)

    assertField(ReviewEditors.KG, "62.5")
    assertField(ReviewEditors.REPS, "6")
    val set = saveAll(debrief).setLogs.single { it.blockIndex == 0 }
    assertEquals(62.5, set.kg)
    assertEquals(6, set.reps)
  }

  @Test
  fun `the editor of a run and its typed values survive a recreation`() {
    val debrief = openReview()
    openEditor(PLANNED_RUN_ROW)
    type(ReviewEditors.DISTANCE, "2100")
    type(ReviewEditors.TIME, "10:30")

    recreate(debrief)

    assertField(ReviewEditors.DISTANCE, "2100")
    assertField(ReviewEditors.TIME, "10:30")
    val run = saveAll(debrief).setLogs.single { it.blockIndex == 1 }
    assertEquals(2_100.0, run.distanceM)
    assertEquals(630, run.timeSec)
  }

  @Test
  fun `the time-cap switch and the values on both of its sides survive a recreation`() {
    val debrief = openReview()
    openEditor(FOR_TIME_ROW)
    type(ReviewEditors.TIME, "8:45")
    toggleCap()
    type(ReviewEditors.ROUNDS, "4")
    type(ReviewEditors.EXTRA_REPS, "7")

    recreate(debrief)

    compose.onNodeWithTag(ReviewEditors.CAPPED).assertIsOn()
    assertField(ReviewEditors.ROUNDS, "4")
    assertField(ReviewEditors.EXTRA_REPS, "7")
    toggleCap()
    compose.onNodeWithTag(ReviewEditors.CAPPED).assertIsOff()
    assertField(ReviewEditors.TIME, "8:45")
    toggleCap()
    val result = saveAll(debrief).metconResults.single { it.blockIndex == 2 }
    assertEquals(true, result.cappedOut)
    assertEquals(4, result.rounds)
    assertEquals(7, result.extraReps)
  }

  @Test
  fun `the AMRAP editor survives a change of the language and the font scale`() {
    val debrief = openReview()
    openEditor(AMRAP_ROW)
    type(ReviewEditors.ROUNDS, "6")
    type(ReviewEditors.EXTRA_REPS, "11")

    recreate(debrief, language = "ru", fontScale = 2f)

    assertField(ReviewEditors.ROUNDS, "6")
    assertField(ReviewEditors.EXTRA_REPS, "11")
    val result = saveAll(debrief).metconResults.single { it.blockIndex == 3 }
    assertEquals(6, result.rounds)
    assertEquals(11, result.extraReps)
  }

  @Test
  fun `a decimal comma typed in Russian is saved as the same number in English`() =
    assertDecimalKept(typed = "62,5", from = "ru", to = "en")

  @Test
  fun `a decimal point typed in English is saved as the same number in Russian`() =
    assertDecimalKept(typed = "62.5", from = "en", to = "ru")

  @Test
  fun `a recreation after Save does not open the editor again`() {
    val debrief = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")
    saveEditor()

    recreate(debrief)

    assertEditors(0)
    assertEquals(6, saveReview(debrief).setLogs.single { it.blockIndex == 0 }.reps)
  }

  @Test
  fun `a recreation after Back does not open the editor again`() {
    val debrief = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")
    pressBack()

    recreate(debrief)

    assertEditors(0)
    assertEquals(8, saveReview(debrief).setLogs.single { it.blockIndex == 0 }.reps)
  }

  @Test
  fun `Back discards the typed value and the row opens with the stored one`() {
    openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")

    pressBack()
    assertEditors(0)
    openEditor(SET_ROW)

    assertField(ReviewEditors.REPS, "8")
  }

  @Test
  fun `Back after a recreation discards the typed value as well`() {
    val debrief = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")
    recreate(debrief)
    assertField(ReviewEditors.REPS, "6")

    pressBack()
    assertEditors(0)
    openEditor(SET_ROW)

    assertField(ReviewEditors.REPS, "8")
  }

  @Test
  fun `another row opened after a recreation shows its own values`() {
    val debrief = openReview()
    openEditor(FOR_TIME_ROW)
    toggleCap()
    type(ReviewEditors.ROUNDS, "4")
    recreate(debrief)
    assertField(ReviewEditors.ROUNDS, "4")
    pressBack()

    openEditor(AMRAP_ROW)

    assertField(ReviewEditors.ROUNDS, "5")
    assertField(ReviewEditors.EXTRA_REPS, "3")
  }

  @Test
  fun `process death with an open editor restores Summary without an editor`() {
    val killed = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")

    val restored = EditorDebrief(appScope, savedState = killed.savedState)
    recreate(restored)

    assertEquals(DebriefUiState.Idle, restored.phase)
    assertEditors(0)
  }

  @Test
  fun `a review built again after process death does not open the old editor`() {
    val killed = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")
    val restored = EditorDebrief(appScope, savedState = killed.savedState)
    recreate(restored)

    compose.runOnIdle { restored.review() }
    compose.waitForIdle()

    assertIs<DebriefUiState.Review>(restored.phase)
    assertEditors(0)
    openEditor(SET_ROW)
    assertField(ReviewEditors.REPS, "8")
  }

  @Test
  fun `a restored editor whose row is gone stays closed`() {
    openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")

    // The restored screen finds a review of another plan: it has no row of the open editor.
    val other = EditorDebrief(appScope, plan = onlyAmrapPlan, answer = ONLY_AMRAP_FACT)
    compose.runOnIdle { other.review() }
    recreate(other)

    val rows = assertIs<DebriefUiState.Review>(other.phase).rows
    assertEquals(listOf("b:0"), rows.map { it.key })
    assertEditors(0)
    openEditor("b:0")
    assertField(ReviewEditors.ROUNDS, "5")
  }

  @Test
  fun `two taps on a row open one editor and one Back closes it`() {
    openReview()

    tapTwice("summary-review-row-$SET_ROW")
    assertEditors(1)
    pressBack()

    assertEditors(0)
  }

  @Test
  fun `two taps on Save apply the values once`() {
    val debrief = openReview()
    openEditor(SET_ROW)
    type(ReviewEditors.REPS, "6")

    tapTwice(ReviewEditors.SAVE)

    assertEditors(0)
    val sets = saveReview(debrief).setLogs.filter { it.blockIndex == 0 }
    assertEquals(listOf<Int?>(6), sets.map { it.reps })
  }

  private fun assertDecimalKept(typed: String, from: String, to: String) {
    val debrief = openReview(language = from)
    openEditor(SET_ROW)
    type(ReviewEditors.KG, typed)

    recreate(debrief, language = to)

    assertEditors(1)
    assertEquals(62.5, saveAll(debrief).setLogs.single { it.blockIndex == 0 }.kg)
  }

  private val EditorDebrief.phase: DebriefUiState?
    get() = (viewModel.state.value as SummaryVmUiState.Ready).summary.debrief

  private fun openReview(language: String = "en"): EditorDebrief {
    val debrief = EditorDebrief(appScope)
    show(debrief, language, fontScale = 1f)
    compose.runOnIdle { debrief.review() }
    compose.waitForIdle()
    assertIs<DebriefUiState.Review>(debrief.phase)
    return debrief
  }

  /** Destroys the activity and shows [debrief] in the new one, which gets the saved state. */
  private fun recreate(
    debrief: EditorDebrief,
    language: String = "en",
    fontScale: Float = 1f,
  ) {
    scenario.recreate()
    show(debrief, language, fontScale)
  }

  private fun show(debrief: EditorDebrief, language: String, fontScale: Float) {
    scenario.onActivity { activity ->
      activity.configure(language, fontScale)
      activity.setContent { AppTheme { Surface { SummaryRoute(debrief.viewModel, onDone = {}) } } }
    }
    compose.waitForIdle()
  }

  /**
   * The editor window reads the language from the activity, so a composition local is not enough.
   */
  private fun ComponentActivity.configure(language: String, scale: Float) {
    val changed =
      Configuration(resources.configuration).apply {
        setLocale(Locale.forLanguageTag(language))
        fontScale = scale
      }
    // The only way to change the resources of this one activity.
    @Suppress("DEPRECATION") resources.updateConfiguration(changed, resources.displayMetrics)
  }

  /** Taps the plan side of the row: the actual side of a set has a weight field of its own. */
  private fun openEditor(row: String) {
    compose.onNodeWithTag("summary-review-row-$row").performScrollTo().performTouchInput {
      click(Offset(width / 4f, centerY))
    }
    compose.waitForIdle()
    assertEditors(1)
  }

  private fun type(field: String, text: String) {
    compose.onNodeWithTag(field).performScrollTo().performTextReplacement(text)
    compose.waitForIdle()
  }

  private fun toggleCap() {
    compose.onNodeWithTag(ReviewEditors.CAPPED).performScrollTo().performClick()
    compose.waitForIdle()
  }

  private fun assertField(field: String, text: String) {
    compose.onNodeWithTag(field).assertTextContains(text)
  }

  private fun assertEditors(count: Int) {
    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(count)
  }

  private fun saveEditor() {
    compose.onNodeWithTag(ReviewEditors.SAVE).performScrollTo().performClick()
    compose.waitForIdle()
    assertEditors(0)
  }

  /** Saves the review and returns the facts that reached the storage. */
  private fun saveReview(debrief: EditorDebrief): DebriefFacts {
    compose.onNodeWithTag(SummaryTags.PINNED).performClick()
    compose.waitForIdle()
    assertEquals(1, debrief.stored.size, "saved reviews")
    return debrief.stored.first()
  }

  private fun saveAll(debrief: EditorDebrief): DebriefFacts {
    saveEditor()
    return saveReview(debrief)
  }

  /** Both taps land before the screen can react to the first one. */
  private fun tapTwice(tag: String) {
    val node = compose.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)
    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()
  }

  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the editor is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the editor has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
    compose.waitForIdle()
  }
}
