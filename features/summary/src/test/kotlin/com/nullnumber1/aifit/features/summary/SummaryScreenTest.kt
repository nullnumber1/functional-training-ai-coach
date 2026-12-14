package com.nullnumber1.aifit.features.summary

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryScreenTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val testState = mutableStateOf(sampleState())
  private val testDebrief = mutableStateOf<DebriefUiState?>(null)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
    compose.mainClock.autoAdvance = true
  }

  @Test
  fun `tapping the checked block rating clears it`() {
    val ratings = mutableListOf<Pair<Int, BlockRating?>>()
    render(
      state =
        sampleState(blocks = listOf(BlockSummary("Warm-up", BlockRating.Easy, BlockKind.Warmup))),
      onBlockRating = { index, rating -> ratings += index to rating },
    )

    compose.onNodeWithText(label(R.string.summary_rating_easy)).performClick()
    compose.onNodeWithText(label(R.string.summary_rating_hard)).performClick()

    assertEquals(listOf(0 to null, 0 to BlockRating.Hard), ratings)
  }

  @Test
  fun `how it went field shows the shared length limit`() {
    render()

    val note = sampleState().howItWent
    val counter =
      ApplicationProvider.getApplicationContext<Context>()
        .resources
        .getQuantityString(
          R.plurals.summary_how_it_went_length,
          note.length,
          note.length,
          2_000,
        )
    compose.onNodeWithText(counter).assertExists()
  }

  @Test
  fun `dictation button is clickable`() {
    var dictations = 0
    render(onDictate = { dictations++ })

    compose.onNodeWithContentDescription("Dictate").assertExists().performClick()

    assertEquals(1, dictations)
  }

  @Test
  fun `unset effort is not drawn with tabular figures`() {
    render(state = sampleState(effort = null))

    assertNotTabular(label(R.string.summary_effort_unset))
  }

  @Test
  fun `effort number is tabular, its scale is not, and TalkBack hears one phrase`() {
    render()

    assertEquals("tnum", layoutOf("8").layoutInput.style.fontFeatureSettings)
    assertNotTabular(label(R.string.summary_effort_scale, MAX))
    compose
      .onNodeWithContentDescription(label(R.string.summary_effort_value, 8, MAX))
      .assertExists()
    compose.onAllNodesWithText("8", useUnmergedTree = false).assertCountEquals(0)
    compose
      .onAllNodesWithText(label(R.string.summary_effort_scale, MAX), useUnmergedTree = false)
      .assertCountEquals(0)
  }

  @Test
  fun `three islands enter in order and state changes do not replay the animation`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    render()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertEquals(3, alphas.size)
    assertEquals(0f, alphas[1], 0f)
    assertEquals(0f, alphas[2], 0f)

    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.waitForIdle()
    assertTrue("islands did not settle: ${entranceAlphas()}", entranceAlphas().all { settled(it) })

    compose.runOnIdle {
      testState.value =
        testState.value.copy(
          effort = 3,
          howItWent = "Changed",
          blocks = sampleBlocks(rating = BlockRating.Ok),
        )
    }
    compose.mainClock.advanceTimeByFrame()
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
    assertTrue(
      "state change replayed the entrance: ${entranceAlphas()}",
      entranceAlphas().all { settled(it) },
    )
  }

  @Test
  fun `zero animator scale shows every island immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    compose.mainClock.autoAdvance = false
    render()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertEquals(3, alphas.size)
    assertTrue("animated despite reduced motion: $alphas", alphas.all { it == 1f })
  }

  @Test
  fun `empty block list enters with only two islands`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    render(state = sampleState(blocks = emptyList()))
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    assertEquals(2, entranceAlphas().size)
  }

  /**
   * Regression guard: Compose itself keeps the focused field visible when the keyboard shrinks the
   * scroll area, so no explicit bringIntoView is needed here (#401).
   */
  @Test
  fun `opening the keyboard scrolls the note and the save button above it`() {
    val density =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density
    val keyboardPx = (KEYBOARD_DP * density).toInt()
    val ime = mutableStateOf(0)
    compose.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.WindowInsets(
          WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, ime.value))
            .build(),
        ),
      ) {
        AppTheme {
          Surface {
            SummaryScreen(
              state = sampleState(),
              onEffort = {},
              onBlockRating = { _, _ -> },
              onHowItWent = {},
              onDictate = {},
              onSave = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()

    val noteLabel = label(R.string.summary_how_it_went)
    val screenHeight =
      ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.heightPixels
    val keyboardTop = screenHeight.toFloat() - keyboardPx
    assertTrue(
      "note starts above the future keyboard top: $keyboardTop",
      boundsOf(noteLabel).bottom > keyboardTop,
    )

    compose.onNode(hasSetTextAction()).performClick()
    compose.runOnIdle { ime.value = keyboardPx }
    compose.waitForIdle()

    val note = boundsOf(noteLabel)
    val save = boundsOf(label(R.string.summary_save))
    assertTrue("note below keyboard: $note", note.top >= 0f && note.bottom <= keyboardTop)
    assertTrue("save below keyboard: $save", save.top >= 0f && save.bottom <= keyboardTop)
    assertTrue("note overlaps save: $note, $save", note.bottom <= save.top)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `English double font unset effort keeps every text and gap whole`() = assertDoubleFont(null)

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `English double font known effort keeps every text and gap whole`() = assertDoubleFont(8)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian double font unset effort keeps every text and gap whole`() = assertDoubleFont(null)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian double font known effort keeps every text and gap whole`() = assertDoubleFont(8)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `clipped text fails the layout helper`() {
    val clipped = "A very long line that cannot fit a narrow fixed box"
    compose.setContent {
      AppTheme { Box(Modifier.width(64.dp).height(8.dp)) { Text(clipped, maxLines = 1) } }
    }
    val failure = runCatching { checkLayout(clipped) }.exceptionOrNull()
    assertTrue("clipped text must fail the layout helper, got $failure", failure is AssertionError)
  }

  /** Every visible text fits its own layout and the screen; single-line labels stay unwrapped. */
  private fun assertDoubleFont(effort: Int?) {
    render(state = sampleState(effort = effort))
    assertAllTextsFit(effort)
    assertRatingsInline()
    assertGaps(effort)
  }

  private fun assertAllTextsFit(effort: Int?) {
    val save = label(R.string.summary_save)
    val singleLine =
      listOfNotNull(save, "2", if (effort == null) label(R.string.summary_effort_unset) else null)
    val effortTexts =
      if (effort == null) emptyList() else listOf("8", label(R.string.summary_effort_scale, MAX))
    val texts =
      listOf(
        "Morning strength",
        label(R.string.summary_effort_label),
        label(R.string.summary_blocks_label),
        "Warm-up",
        "Strength",
        label(R.string.summary_how_it_went),
      ) + singleLine + effortTexts
    texts.distinct().forEach { text ->
      assertFullyVisible(text, text in singleLine, scroll = text != save)
    }
  }

  /**
   * All three choices of both blocks stay inline; an overflow menu would hide one from the check.
   */
  private fun assertRatingsInline() {
    val ratings =
      listOf(
        label(R.string.summary_rating_easy),
        label(R.string.summary_rating_ok),
        label(R.string.summary_rating_hard),
      )
    ratings.forEach { text ->
      compose.onAllNodesWithText(text, useUnmergedTree = true).assertCountEquals(2)
    }
    listOf(0, 1).forEach { block ->
      ratings.forEach { text -> assertFullyVisible(text, true, occurrence = block) }
    }
    compose.onAllNodesWithText("More options", useUnmergedTree = true).assertCountEquals(0)
    compose.onAllNodesWithContentDescription("More options").fetchSemanticsNodes().forEach { menu ->
      assertTrue("overflow menu is shown: ${menu.boundsInRoot}", menu.boundsInRoot.width == 0f)
    }
  }

  private fun assertGaps(effort: Int?) {
    val gap = with(compose.density) { AppTheme.spacing.s.toPx() }
    if (effort != null) {
      val number = boundsOf("8")
      val scale = boundsOf(label(R.string.summary_effort_scale, MAX))
      assertTrue(
        "effort gap ${scale.left - number.right} < $gap",
        scale.left - number.right >= gap - 1f,
      )
    }
    listOf(0, 1).forEach { index ->
      val icon =
        compose
          .onNode(hasTestTag(SummaryTags.blockIcon(index)), useUnmergedTree = true)
          .fetchSemanticsNode()
      val row = checkNotNull(icon.parent).boundsInRoot
      val title = boundsOf(if (index == 0) "Warm-up" else "Strength")
      assertTrue("block icon has no width: ${icon.boundsInRoot}", icon.boundsInRoot.width > 0f)
      assertTrue(
        "block icon escapes its row: ${icon.boundsInRoot}, $row",
        icon.boundsInRoot.left >= row.left - 1f && icon.boundsInRoot.right <= row.right + 1f,
      )
      assertTrue(
        "block icon gap ${title.left - icon.boundsInRoot.right} < $gap",
        title.left - icon.boundsInRoot.right >= gap - 1f,
      )
    }
  }

  private fun assertFullyVisible(
    text: String,
    singleLine: Boolean,
    scroll: Boolean = true,
    occurrence: Int = 0,
  ) {
    val node = nodeFor(text, occurrence)
    if (scroll) node.performScrollTo()
    val bounds = node.fetchSemanticsNode().boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$text outside screen horizontally: $bounds",
      bounds.left >= -1f && bounds.right <= screen.width + 1f,
    )
    assertTrue(
      "$text outside screen vertically: $bounds",
      bounds.top >= -1f && bounds.bottom <= screen.height + 1f,
    )
    checkLayout(text, singleLine, bounds, occurrence)
  }

  /**
   * `hasVisualOverflow` is not used: a text narrower than its constraint reports a false width
   * overflow in Compose 1.13 (see `EditSheetsScreenshotTest.kt`). The intrinsic width of the
   * longest unbroken line fitting the laid-out box is the sound check, and it still catches a real
   * clip.
   */
  private fun checkLayout(
    text: String,
    singleLine: Boolean = false,
    bounds: androidx.compose.ui.geometry.Rect? = null,
    occurrence: Int = 0,
  ) {
    val layout = layoutOf(text, occurrence)
    val intrinsics = layout.multiParagraph.intrinsics
    // Wrapped text needs its longest word to fit; a single line needs the whole phrase to fit.
    val requiredWidth =
      if (singleLine) intrinsics.maxIntrinsicWidth else intrinsics.minIntrinsicWidth
    assertFalse("$text overflows its height", layout.didOverflowHeight)
    assertTrue(
      "$text is clipped in a ${layout.size} box: needs=$requiredWidth, lines=${layout.lineCount}",
      requiredWidth <= layout.size.width + 0.5f,
    )
    if (bounds != null) {
      assertTrue(
        "$text box narrower than its layout: $bounds",
        bounds.width >= layout.size.width - 1f,
      )
      assertTrue(
        "$text box shorter than its layout: $bounds",
        bounds.height >= layout.size.height - 1f,
      )
    }
    if (singleLine) {
      assertEquals(1, layout.lineCount)
    }
  }

  private fun nodeFor(text: String, occurrence: Int = 0) =
    compose.onAllNodesWithText(text, useUnmergedTree = true)[occurrence]

  private fun layoutOf(text: String, occurrence: Int = 0): TextLayoutResult {
    val node = nodeFor(text, occurrence).fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results))
    return results.single()
  }

  private fun assertNotTabular(text: String) {
    assertFalse(
      "$text uses tabular figures",
      layoutOf(text).layoutInput.style.fontFeatureSettings == "tnum",
    )
  }

  private fun boundsOf(text: String) =
    compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun settled(alpha: Float) = kotlin.math.abs(alpha - 1f) < 0.05f

  private fun entranceAlphas(): List<Float> {
    val values = mutableListOf<Float>()
    fun visit(node: SemanticsNode) {
      if (EntranceSemantics.Alpha in node.config) values += node.config[EntranceSemantics.Alpha]
      node.children.forEach { visit(it) }
    }
    visit(compose.onRoot().fetchSemanticsNode())
    return values
  }

  @Test
  fun `a done set without extracted kg keeps an editable weight cell`() {
    val row =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Back squat"),
        plan = ReviewValues(kg = 60.0, reps = 8),
        actual = ReviewValues(reps = 6, done = true),
        editableKg = true,
      )
    val skipped = row.copy(key = "s:0:0:1", actual = ReviewValues(done = false), editableKg = false)
    val phase = DebriefUiState.Review(listOf(row, skipped))
    val edited = mutableListOf<Pair<String, Double?>>()
    render(
      state = sampleState(debrief = phase),
      debrief = phase,
      debriefCallbacks =
        DebriefCallbacks(
          onContinue = {},
          onAnswer = {},
          onSend = {},
          onEnough = {},
          onKgChanged = { key, kg -> edited += key to kg },
          onRowEdited = { _, _ -> },
          onRetry = {},
          onSaveWithoutDetails = {},
          onSave = {},
          onDictate = {},
        ),
    )

    compose.onNodeWithTag("summary-review-kg-s:0:0:0").assertExists().performTextReplacement("62.5")
    // A skipped set has no weight cell and is not reported as missing one (F19 clarification 2).
    compose.onNodeWithTag("summary-review-kg-s:0:0:1").assertDoesNotExist()
    compose.onNodeWithText(label(R.string.summary_debrief_skipped)).assertExists()

    assertEquals(listOf("s:0:0:0" to 62.5), edited)
  }

  @Test
  fun `an editor weight change refreshes the inline weight cell`() {
    val tag = "summary-review-kg-s:0:0:0"
    val row =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Back squat"),
        plan = ReviewValues(),
        actual = ReviewValues(kg = 60.0, done = true),
        editableKg = true,
      )
    render(debrief = DebriefUiState.Review(listOf(row)))
    compose.onNodeWithTag(tag).performTextReplacement("62.5")
    assertEquals("62.5", inlineKg(tag))

    val edited = row.copy(actual = row.actual?.copy(kg = 70.0), revision = 1)
    compose.runOnIdle { testDebrief.value = DebriefUiState.Review(listOf(edited)) }
    compose.waitForIdle()

    assertEquals("70", inlineKg(tag))
  }

  private fun inlineKg(tag: String): String =
    compose.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  private fun render(
    state: SummaryUiState = sampleState(),
    onBlockRating: (Int, BlockRating?) -> Unit = { _, _ -> },
    onDictate: () -> Unit = {},
    debrief: DebriefUiState? = null,
    debriefCallbacks: DebriefCallbacks =
      DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
  ) {
    testState.value = state
    testDebrief.value = debrief
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state = testState.value,
            onEffort = {},
            onBlockRating = onBlockRating,
            onHowItWent = {},
            onDictate = onDictate,
            onSave = {},
            debrief = testDebrief.value,
            debriefCallbacks = debriefCallbacks,
          )
        }
      }
    }
  }

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private companion object {
    const val MAX = SummaryUiState.MAX_EFFORT
    const val SETTLE_MS = 2 * 80L + 400L + 16L
    const val KEYBOARD_DP = 320f

    fun sampleBlocks(rating: BlockRating? = BlockRating.Easy) =
      listOf(
        BlockSummary("Warm-up", rating, BlockKind.Warmup),
        BlockSummary("Strength", BlockRating.Hard, BlockKind.Strength),
      )

    fun sampleState(
      effort: Int? = 8,
      blocks: List<BlockSummary> = sampleBlocks(),
      debrief: DebriefUiState? = null,
    ) =
      SummaryUiState(
        workoutTitle = "Morning strength",
        blocks = blocks,
        effort = effort,
        howItWent = "Felt strong, squats were heavy.",
        debrief = debrief,
      )
  }
}
