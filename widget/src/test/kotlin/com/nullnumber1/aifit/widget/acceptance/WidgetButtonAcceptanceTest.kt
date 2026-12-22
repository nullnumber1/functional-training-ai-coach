package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.R
import com.nullnumber1.aifit.widget.WidgetIntents
import com.nullnumber1.aifit.widget.WidgetState
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN = "en-420dpi"
private const val RU = "ru-420dpi"
private const val SIZE_TOLERANCE_DP = 1f

/**
 * Acceptance tests of #636: the button of the widget keeps its distance from the text and looks the
 * same in both states. They measure the views that the launcher shows, at the density of a Pixel 7.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN)
class WidgetButtonAcceptanceTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val cells = listOf(twoByTwo, threeByTwo, fourByTwo)
  private val smallestCell = DpSize(110.dp, 110.dp)

  @Test
  fun `the button of a workout keeps the gap in every cell in English`() =
    assertWorkoutButton(ENGLISH_TITLE)

  @Test
  @Config(qualifiers = RU)
  fun `the button of a workout keeps the gap in every cell in Russian`() =
    assertWorkoutButton(RUSSIAN_TITLE)

  @Test
  @Config(fontScale = 2f)
  fun `the button of a workout keeps the gap at font scale two in English`() =
    assertWorkoutButtonAtLargeFont(ENGLISH_TITLE)

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the button of a workout keeps the gap at font scale two in Russian`() =
    assertWorkoutButtonAtLargeFont(RUSSIAN_TITLE)

  @Test fun `Generate keeps the gap in every cell in English`() = assertGenerateButton()

  @Test
  @Config(qualifiers = RU)
  fun `Generate keeps the gap in every cell in Russian`() = assertGenerateButton()

  @Test
  @Config(fontScale = 2f)
  fun `Generate keeps the gap at font scale two in English`() = assertGenerateButton()

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `Generate keeps the gap at font scale two in Russian`() = assertGenerateButton()

  @Test
  fun `the button and its gap never push out a chip or a detail`() {
    listOf(twoByTwo, fourByTwo).forEach { cell ->
      listOf(false, true).forEach { inProgress ->
        assertButtonCostsNothing(context, sceneWorkout(inProgress = inProgress), cell.width.value)
      }
    }
  }

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the button and its gap never push out a chip or a detail at font scale two`() {
    listOf(twoByTwo, fourByTwo).forEach { cell ->
      assertButtonCostsNothing(context, sceneWorkout(), cell.width.value)
    }
  }

  @Test
  fun `Generate has an icon and the full width like Continue`() {
    val generate = assertSameForm()
    val label = assertNotNull(generate.label, "no label")
    assertEquals(context.getString(R.string.widget_generate), label.text)
    assertNotNull(generate.icon, "no icon next to the label")
    val content = fourByThree.width.value - 2 * CONTENT_PADDING_DP
    assertClose(content, generate.area.width, "width of the button")
  }

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `Generate keeps only the icon where Continue does`() {
    val generate = assertSameForm()
    assertNull(generate.label, "a label at font scale two")
    assertNotNull(generate.icon, "no icon")
    assertEquals(context.getString(R.string.widget_generate), generate.description)
  }

  @Test
  fun `Continue and Start open the workout with and without a label`() {
    listOf(true, false).forEach { inProgress ->
      val scene = renderScene(context, sceneWorkout(inProgress = inProgress), fourByThree)
      assertNotNull(scene.button?.label, "setup: a button with a label")
      assertOpensWorkout(scene)
    }
  }

  @Test
  @Config(fontScale = 2f)
  fun `Continue and Start open the workout from the icon`() {
    listOf(true, false).forEach { inProgress ->
      val scene = renderScene(context, sceneWorkout(inProgress = inProgress), fourByThree)
      assertNotNull(scene.button, "setup: a button")
      assertNull(scene.button?.label, "setup: a button without a label")
      assertOpensWorkout(scene)
    }
  }

  @Test
  fun `Generate opens the generation from the labelled button`() {
    val scene = renderScene(context, WidgetState.NoNext(4), fourByTwo)
    assertNotNull(scene.button?.label, "no label")
    assertOpensGeneration(scene)
  }

  @Test
  @Config(fontScale = 2f)
  fun `Generate opens the generation from the icon`() {
    val scene = renderScene(context, WidgetState.NoNext(4), fourByTwo)
    assertNull(scene.button?.label, "a label at font scale two")
    assertOpensGeneration(scene)
  }

  @Test
  @Config(qualifiers = RU)
  fun `the number of days stays on one line with the next word`() {
    (110..360 step 5).forEach { width ->
      val scene = renderScene(context, WidgetState.NoNext(4), DpSize(width.dp, 217.dp))
      val split = scene.texts.flatMap { it.lines }.filter { it.lastOrNull()?.isDigit() == true }
      assertEquals(emptyList(), split, "a line ends with the number at $width dp")
    }
  }

  /** The smallest cell the launcher allows: the only action stays, the text gives way whole. */
  @Test
  @Config(qualifiers = RU)
  fun `Generate is whole in the smallest cell`() {
    assertSmallestCell(WidgetState.NoNext(4))
    assertSmallestCell(WidgetState.NoNext(null))
  }

  private fun assertSmallestCell(state: WidgetState.NoNext) {
    val generate = renderScene(context, state, smallestCell).assertButton("$state")
    assertEquals(
      context.getString(R.string.widget_generate),
      generate.label?.text ?: generate.description,
    )
  }

  private fun assertWorkoutButton(title: String) {
    cells.forEach { cell ->
      listOf(false, true).forEach { inProgress ->
        val case = "$cell, in progress: $inProgress"
        val scene = renderScene(context, sceneWorkout(title, inProgress), cell)
        scene.assertButton(case)
      }
    }
  }

  /** The 2x2, 3x2 and 4x2 cells have no room for the button here, the taller one has. */
  private fun assertWorkoutButtonAtLargeFont(title: String) {
    listOf(false, true).forEach { inProgress ->
      val state = sceneWorkout(title, inProgress)
      cells.forEach { cell ->
        val scene = renderScene(context, state, cell)
        scene.assertSound("$cell, in progress: $inProgress")
        scene.assertGap("$cell, in progress: $inProgress")
      }
      renderScene(context, state, fourByThree).assertButton("$fourByThree, $inProgress")
    }
  }

  private fun assertGenerateButton() {
    cells.forEach { cell ->
      listOf(null, 0, 1, 4, 15).forEach { days ->
        val scene = renderScene(context, WidgetState.NoNext(days), cell)
        scene.assertButton("$cell, $days days")
        assertTrue(scene.texts.isNotEmpty(), "$cell, $days days: no text")
      }
    }
  }

  /** Both states in one cell: the buttons differ only in their words and their action. */
  private fun assertSameForm(): SceneButton {
    val workout = renderScene(context, sceneWorkout(inProgress = true), fourByThree)
    val expected = assertNotNull(workout.button, "setup: no Continue")
    val scene = renderScene(context, WidgetState.NoNext(4), fourByThree)
    val actual = assertNotNull(scene.button, "no Generate")
    assertEquals(expected.label == null, actual.label == null, "only one button has a label")
    assertClose(expected.area.height, actual.area.height, "height of the button")
    assertClose(expected.area.width, actual.area.width, "width of the button")
    val expectedIcon = assertNotNull(expected.icon, "setup: no icon on Continue")
    val actualIcon = assertNotNull(actual.icon, "no icon on Generate")
    assertClose(expectedIcon.width, actualIcon.width, "width of the icon")
    assertClose(expectedIcon.height, actualIcon.height, "height of the icon")
    return actual
  }

  private fun assertClose(expected: Float, actual: Float, name: String) {
    assertTrue(abs(expected - actual) <= SIZE_TOLERANCE_DP, "$name: $actual, expected $expected")
  }

  private fun assertOpensWorkout(scene: WidgetScene) {
    val intent = scene.tapButton()
    assertEquals(SCENE_WORKOUT_ID, intent.getStringExtra(WidgetIntents.EXTRA_WORKOUT_ID))
    assertFalse(intent.hasExtra(WidgetIntents.EXTRA_GENERATE))
  }

  private fun assertOpensGeneration(scene: WidgetScene) {
    val intent = scene.tapButton()
    assertTrue(intent.getBooleanExtra(WidgetIntents.EXTRA_GENERATE, false))
    assertFalse(intent.hasExtra(WidgetIntents.EXTRA_WORKOUT_ID))
  }
}
