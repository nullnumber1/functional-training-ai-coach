package com.nullnumber1.aifit.features.summary.acceptance

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.ui.component.BlockSummary as BlockSummaryKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.robolectric.shadows.ShadowDialog

private const val SCREEN_TAG = "block-sheet-test-screen"

internal const val SHEET_JUMP_ID = "synthetic_jump"
internal const val SHEET_JUMP = "Box jump"
internal const val SHEET_JUMP_RU = "Прыжок на ящик"
internal const val SHEET_JUMP_STEP = "Land softly on the box"
internal const val SHEET_SWING_ID = "synthetic_swing"
internal const val SHEET_SWING = "Kettlebell swing"
internal const val SHEET_SWING_STEP = "Drive the hips forward"
internal const val SHEET_SLED = "Sled push"
internal const val SHEET_SLED_NOTE = "Synthetic sled description"

/** An id that the catalog does not know. */
internal const val SHEET_GHOST_ID = "ghost_lift"

/** An exercise the coach suggested; it is not in the catalog. */
internal val suggestedSled =
  NewExercise(
    SHEET_SLED,
    MovementPattern.Locomotion,
    listOf(Equipment.Bodyweight),
    SHEET_SLED_NOTE,
  )

internal fun sheetItem(
  exerciseId: String?,
  sets: Int = 3,
  reps: Int = 8,
  suggested: NewExercise? = null,
) = Item(exerciseId, suggested, sets, reps, null, null, null, null, null, null)

/** Two exercises with English and Russian names, in the app language [selected]. */
internal class SheetCatalog(private val selected: TextLanguage = TextLanguage.EN) :
  CatalogRepository {
  private val exercises =
    listOf(
      sheetExercise(SHEET_JUMP_ID, SHEET_JUMP, SHEET_JUMP_STEP),
      sheetExercise(SHEET_SWING_ID, SHEET_SWING, SHEET_SWING_STEP),
    )

  override fun language(): TextLanguage = selected

  override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

  override suspend fun all(): List<Exercise> = exercises

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
    mapOf(
      SHEET_JUMP_ID to sheetText(language, SHEET_JUMP, SHEET_JUMP_RU, SHEET_JUMP_STEP),
      SHEET_SWING_ID to sheetText(language, SHEET_SWING, "Махи гирей", SHEET_SWING_STEP),
    )

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    error("not used by the block sheet")

  override suspend fun replaceCustom(exercises: List<Exercise>) =
    error("not used by the block sheet")
}

private fun sheetExercise(id: String, name: String, step: String) =
  Exercise(
    ExerciseId(id),
    name,
    MovementPattern.Locomotion,
    listOf(Equipment.Bodyweight),
    instructions = listOf(step),
  )

private fun sheetText(language: TextLanguage, english: String, russian: String, step: String) =
  ExerciseText(
    if (language == TextLanguage.RU) russian else "",
    english,
    listOf(step),
    language,
  )

/** The screen under test. Its tag separates it from the sheets, which are windows of their own. */
@Composable
internal fun BlockSheetHost(content: @Composable () -> Unit) {
  AppTheme { Surface(Modifier.fillMaxSize().testTag(SCREEN_TAG)) { content() } }
}

private val onScreen: SemanticsMatcher = hasAnyAncestor(hasTestTag(SCREEN_TAG))

/** Entries that stand for a whole block, in the order of the screen. */
internal fun ComposeContentTestRule.blockEntryCount(): Int =
  onAllNodes(SemanticsMatcher.keyIsDefined(BlockSummaryKey).and(onScreen))
    .fetchSemanticsNodes()
    .size

/** The block entry number [index]; a missing one fails as an assertion. */
internal fun ComposeContentTestRule.blockEntry(index: Int): SemanticsNodeInteraction {
  val count = blockEntryCount()
  assertTrue(index < count, "expected block entry ${index + 1}, found $count")
  return onAllNodes(SemanticsMatcher.keyIsDefined(BlockSummaryKey).and(onScreen))[index]
}

internal fun ComposeContentTestRule.openBlock(index: Int) {
  blockEntry(index).performScrollTo().performClick()
  waitForIdle()
  assertEquals(1, openWindows(), "open sheets")
}

/** Both taps land before the screen can react to the first one. */
internal fun ComposeContentTestRule.tapBlockTwice(index: Int) {
  val node = blockEntry(index).performScrollTo().fetchSemanticsNode()
  val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)
  runOnUiThread { listOf(tap(), tap()) }
  waitForIdle()
}

/** Everything the open sheets show or speak. */
internal fun ComposeContentTestRule.sheetTexts(): List<String> {
  val spoken =
    SemanticsMatcher("has a text or a description") {
      SemanticsProperties.Text in it.config || SemanticsProperties.ContentDescription in it.config
    }
  return onAllNodes(spoken.and(onScreen.not()), useUnmergedTree = true)
    .fetchSemanticsNodes(atLeastOneRootRequired = false)
    .flatMap { node ->
      node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
}

internal fun ComposeContentTestRule.assertSheetShows(text: String) {
  val texts = sheetTexts()
  assertTrue(texts.any { text in it }, "the sheet does not show \"$text\": $texts")
}

internal fun ComposeContentTestRule.assertSheetLacks(text: String) {
  val texts = sheetTexts()
  assertTrue(texts.none { text in it }, "the sheet shows \"$text\": $texts")
}

/** Taps the row of the exercise [name] in the block sheet. */
internal fun ComposeContentTestRule.openExercise(name: String) {
  onNode(hasText(name, substring = true).and(hasClickAction()).and(onScreen.not()))
    .performSemanticsAction(SemanticsActions.OnClick)
  waitForIdle()
}

/** Dialog windows on the screen; a sheet is one of them. */
internal fun openWindows(): Int = ShadowDialog.getShownDialogs().count { it.isShowing }

/** Back goes to the top window, as on a device. */
internal fun ComposeContentTestRule.pressBackInSheet() {
  runOnIdle {
    val dialog = ShadowDialog.getShownDialogs().lastOrNull { it.isShowing }
    val owner = dialog?.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()
    checkNotNull(owner) { "no sheet is open" }.onBackPressedDispatcher.onBackPressed()
  }
  waitForIdle()
}

/** Scroll position of the screen under the sheet, in pixels. */
internal fun ComposeContentTestRule.screenScroll(): Float {
  val scrolls =
    onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange).and(onScreen),
        useUnmergedTree = true,
      )
      .fetchSemanticsNodes()
  assertTrue(scrolls.isNotEmpty(), "the screen does not scroll")
  return scrolls.first().config[SemanticsProperties.VerticalScrollAxisRange].value()
}
