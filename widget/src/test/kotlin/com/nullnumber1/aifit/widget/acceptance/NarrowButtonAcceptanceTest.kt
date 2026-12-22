package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.R
import com.nullnumber1.aifit.widget.WidgetState
import kotlin.test.AfterTest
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

/** The 2x2 cell of a Pixel 7. Its width is a fraction and must not be rounded up. */
private val pixelCell = DpSize(179.5.dp, 216.8.dp)

/** Acceptance tests of #660: a 2x2 cell of a real phone gets the button of the workout. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN, application = LiveWidgetApp::class)
class NarrowButtonAcceptanceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private val context: Context
    get() = app

  private var openHost: LiveWidgetHost? = null

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test
  fun `a new workout has Start in the real cell in English`() =
    assertHasButton(ENGLISH_TITLE, inProgress = false)

  @Test
  fun `a started workout has Continue in the real cell in English`() =
    assertHasButton(ENGLISH_TITLE, inProgress = true)

  @Test
  @Config(qualifiers = RU)
  fun `a new workout has Start in the real cell in Russian`() =
    assertHasButton(RUSSIAN_TITLE, inProgress = false)

  @Test
  @Config(qualifiers = RU)
  fun `a started workout has Continue in the real cell in Russian`() =
    assertHasButton(RUSSIAN_TITLE, inProgress = true)

  @Test
  fun `at most one third of the real cell is empty`() {
    listOf(false, true).forEach { inProgress ->
      val scene = renderScene(context, sceneWorkout(ENGLISH_TITLE, inProgress), pixelCell)
      val empty = scene.largestEmptyHeight(pixelCell.height.value)
      val limit = pixelCell.height.value / 3
      assertTrue(
        empty <= limit,
        "in progress $inProgress: ${empty}dp of ${pixelCell.height} are empty",
      )
    }
  }

  @Test
  @Config(fontScale = 2f)
  fun `the summary stays whole at font scale two in English`() = assertLargeFont(ENGLISH_TITLE)

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun `the summary stays whole at font scale two in Russian`() = assertLargeFont(RUSSIAN_TITLE)

  @Test
  @Config(fontScale = 2f)
  fun `a taller cell of the real width gets the button at no cost at font scale two`() =
    assertButtonCostsNothing(context, sceneWorkout(), pixelCell.width.value)

  @Test
  fun `a cell of one column still has no button`() {
    val cell = DpSize(110.dp, pixelCell.height)
    listOf(false, true).forEach { inProgress ->
      val scene = renderScene(context, sceneWorkout(inProgress = inProgress), cell)
      scene.assertSound("$cell")
      assertNull(scene.button, "a button in a cell of one column")
    }
  }

  /** The Russian Continue is the longest label, so it is the first one that a cell would cut. */
  @Test
  @Config(qualifiers = RU)
  fun `the button appears at one width and stays in every wider cell`() {
    val state = sceneWorkout(inProgress = true)
    val widths = (220..360).map { it / 2f }
    val scenes = widths.map { it to renderScene(context, state, DpSize(it.dp, pixelCell.height)) }
    scenes.forEach { (width, scene) -> scene.assertSound("$width dp") }
    val (with, without) = scenes.partition { it.second.button != null }
    with.forEach { (width, scene) ->
      val label = scene.assertButton("$width dp").label
      assertEquals(context.getString(R.string.widget_action_continue), label?.text, "$width dp")
    }
    val first = with.minOfOrNull { it.first } ?: Float.MAX_VALUE
    assertTrue(first <= pixelCell.width.value, "the first width with a button: $first dp")
    assertTrue(without.isNotEmpty(), "every width has a button")
    assertTrue(without.all { it.first < first }, "the button is gone above $first dp")
  }

  @Test
  fun `a widget resized from 4x2 to 2x2 and back always has the button`() {
    val wide = DpSize(360.dp, pixelCell.height)
    listOf(wide, pixelCell, wide).forEach { cell ->
      val label =
        renderScene(context, sceneWorkout(ENGLISH_TITLE), cell).assertButton("$cell").label
      assertEquals(context.getString(R.string.widget_action_start), label?.text, "$cell")
    }
  }

  @Test
  fun `a deleted workout takes Start away from the real cell`() {
    app.store(sceneWorkout(ENGLISH_TITLE))
    val host = LiveWidgetHost(app, pixelCell).also { openHost = it }
    host.start(ENGLISH_TITLE)
    val start = context.getString(R.string.widget_action_start)
    assertTrue(start in host.texts(), "no Start: ${host.texts()}")

    app.store(WidgetState.NoNext(4))
    host.update()
    host.assertShows(context.getString(R.string.widget_generate))
    assertFalse(start in host.texts(), "Start without a workout: ${host.texts()}")
    assertNotNull(host.scene()?.button, "no button without a workout")
  }

  private fun assertHasButton(title: String, inProgress: Boolean) {
    val scene = renderScene(context, sceneWorkout(title, inProgress), pixelCell)
    val action = if (inProgress) R.string.widget_action_continue else R.string.widget_action_start
    val button = scene.assertButton("$pixelCell")
    assertEquals(context.getString(action), button.label?.text)
    assertSummary(scene, title)
  }

  /** Both details, a chip and the whole title are there next to the button. */
  private fun assertSummary(scene: WidgetScene, title: String) {
    val expected =
      listOf(
        title,
        context.getString(R.string.widget_block_warmup),
        context.getString(R.string.widget_planned_minutes, 45),
        context.resources.getQuantityString(R.plurals.widget_exercise_count, 8, 8),
      )
    val shown = scene.texts.map { it.text }
    assertEquals(emptyList(), expected - shown.toSet(), "pushed out by the button: $shown")
  }

  /** There is no room for the button here, so it must not take the place of the chip. */
  private fun assertLargeFont(title: String) {
    val scene = renderScene(context, sceneWorkout(title), pixelCell)
    scene.assertSound("$pixelCell")
    scene.assertGap("$pixelCell")
    val shown = scene.texts.map { it.text }
    assertTrue(title in shown, "the title is cut: $shown")
    assertTrue(context.getString(R.string.widget_block_warmup) in shown, "no chip: $shown")
  }
}

/** The tallest strip of the widget from edge to edge without a text or a button. */
private fun WidgetScene.largestEmptyHeight(height: Float): Float {
  var end = 0f
  var largest = 0f
  (texts.map { it.area } + listOfNotNull(button?.area))
    .sortedBy { it.top }
    .forEach { area ->
      largest = maxOf(largest, area.top - end)
      end = maxOf(end, area.bottom)
    }
  return maxOf(largest, height - end)
}
