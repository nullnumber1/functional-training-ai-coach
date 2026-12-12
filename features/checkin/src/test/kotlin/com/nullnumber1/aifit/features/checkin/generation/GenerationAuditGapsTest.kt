package com.nullnumber1.aifit.features.checkin.generation

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Node-bounds and alignment checks for the generation UI audit of 11 December. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class GenerationAuditGapsTest {

  @get:Rule val compose = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val originalScale = animatorDurationScale(context.contentResolver)

  @Before
  fun pinMotion() {
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      0f,
    )
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      originalScale,
    )
  }

  // Item 3: the counters share the screen center like the rest of the progress column.
  @Test fun `item 3 English normal font counters centered`() = assertCountersCentered()

  @Test
  @Config(fontScale = 2f)
  fun `item 3 English double font counters centered`() = assertCountersCentered()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font counters centered`() = assertCountersCentered()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font counters centered`() = assertCountersCentered()

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 narrow screen counters centered`() = assertCountersCentered()

  private fun assertCountersCentered() {
    render(
      progress =
        WorkoutStreamProgress(
          WorkoutStreamStage.Receiving,
          receivedChars = 420,
          completedBlocks = 2,
        ),
      elapsedSeconds = 12,
    )
    val center = compose.onRoot().fetchSemanticsNode().size.width / 2f
    val tolerance = with(compose.density) { 1.dp.toPx() }
    listOf(
        GenerationTags.DETAIL to
          compose.onNodeWithTag(GenerationTags.DETAIL, useUnmergedTree = true).fetchSemanticsNode(),
        GenerationTags.ELAPSED to
          compose
            .onNodeWithTag(GenerationTags.ELAPSED, useUnmergedTree = true)
            .fetchSemanticsNode(),
      )
      .forEach { (name, node) ->
        assertTrue(
          "$name is not centered: ${node.boundsInRoot}",
          abs(node.boundsInRoot.center.x - center) <= tolerance,
        )
      }
  }

  // Item 3: the dots follow the last line when the caption wraps.
  @Test fun `item 3 English normal font dots on caption baseline`() = assertDotsFollowCaption(false)

  @Test
  @Config(fontScale = 2f)
  fun `item 3 English double font wide screen dots on caption baseline`() =
    assertDotsFollowCaption(false)

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 English double font narrow screen dots on caption baseline`() =
    assertDotsFollowCaption(false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `item 3 Russian normal font dots on caption baseline`() = assertDotsFollowCaption(false)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font wide screen dots on caption baseline`() =
    assertDotsFollowCaption(false)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `item 3 Russian double font dots on last wrapped caption line`() =
    assertDotsFollowCaption(true)

  private fun assertDotsFollowCaption(wraps: Boolean) {
    render()
    val caption = context.getString(R.string.today_generating)
    val node = text(caption)
    val layout = layoutOf(caption)
    if (wraps) assertTrue("'$caption' did not wrap", layout.lineCount >= 2)
    val lastBaseline = node.boundsInRoot.top + layout.getLineBaseline(layout.lineCount - 1)
    val dots =
      compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true).fetchSemanticsNode()
    val gap = abs(dots.boundsInRoot.bottom - lastBaseline)
    assertTrue(
      "dots are $gap px away from the last caption baseline",
      gap <= with(compose.density) { 1.dp.toPx() },
    )
  }

  private fun text(value: String): SemanticsNode {
    val node = compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue("text '$value' is outside the viewport", node.boundsInRoot.height > 0f)
    return node
  }

  private fun layoutOf(value: String): TextLayoutResult {
    val node = compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()
    val results = mutableListOf<TextLayoutResult>()
    assertTrue(
      "no text layout for $value",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) == true,
    )
    return results.single()
  }

  private fun render(
    progress: WorkoutStreamProgress? = null,
    elapsedSeconds: Int? = null,
  ) {
    compose.setContent {
      AppTheme {
        Surface { GenerationProgress(progress = progress, elapsedSeconds = elapsedSeconds) }
      }
    }
    compose.waitForIdle()
  }
}
