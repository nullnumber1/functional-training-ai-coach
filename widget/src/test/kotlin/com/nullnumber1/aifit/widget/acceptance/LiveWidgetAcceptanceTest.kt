package com.nullnumber1.aifit.widget.acceptance

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.WidgetSnapshot
import com.nullnumber1.aifit.widget.WidgetState
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** #630: a pinned widget whose session is alive follows the stored state and the configuration. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en", application = LiveWidgetApp::class)
class LiveWidgetAcceptanceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private val threeByTwo = DpSize(270.dp, 217.dp)
  private val fourByTwo = DpSize(360.dp, 217.dp)

  private var openHost: LiveWidgetHost? = null

  private fun host(cell: DpSize = fourByTwo): LiveWidgetHost =
    LiveWidgetHost(app, cell).also { openHost = it }

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test
  fun `a started workout replaces the last workout text without a resize`() {
    app.store(WidgetState.NoNext(0))
    val host = host()
    host.start("Last workout today")

    app.store(runningWorkout())
    host.update()

    host.assertShows(WORKOUT_TITLE)
    host.assertShows("Continue")
    assertFalse("Generate" in host.texts(), "stale action: ${host.texts()}")
  }

  @Test
  fun `a deleted workout leaves the widget with Generate and without its title`() {
    app.store(runningWorkout())
    val host = host()
    host.start(WORKOUT_TITLE)

    app.store(WidgetState.NoNext(null))
    host.update()

    host.assertShows("No workouts yet")
    host.assertShows("Generate")
    assertFalse(WORKOUT_TITLE in host.texts(), "deleted title: ${host.texts()}")
  }

  @Test
  fun `an update after a language change shows the strings of the new language`() {
    app.store(runningWorkout())
    val host = host()
    host.start("Continue")

    RuntimeEnvironment.setQualifiers("+ru")
    host.update()

    host.assertShows("Продолжить")
    host.assertShows("В процессе")
    assertFalse("Continue" in host.texts(), "old language: ${host.texts()}")
  }

  @Test
  fun `a new session after a language change starts in the new language`() {
    RuntimeEnvironment.setQualifiers("+ru")
    app.store(runningWorkout())

    host().start("Продолжить")
  }

  @Test
  fun `a 3x2 widget is drawn again and fits its cell after the font scale grows to two`() {
    assertFitsAfterFontScaleChange(threeByTwo)
  }

  @Test
  fun `a 4x2 widget is drawn again and fits its cell after the font scale grows to two`() {
    assertFitsAfterFontScaleChange(fourByTwo)
  }

  @Test
  fun `a new session at font scale two fits a 3x2 cell`() {
    assertNewSessionFits(threeByTwo)
  }

  @Test
  fun `a new session at font scale two fits a 4x2 cell`() {
    assertNewSessionFits(fourByTwo)
  }

  @Test
  fun `a failed load shows the empty state and the next update recovers`() {
    app.load = { error("synthetic storage failure") }
    val host = host()
    host.start("No workouts yet")
    assertTrue("Generate" in host.texts())

    app.store(runningWorkout())
    host.update()

    host.assertShows(WORKOUT_TITLE)
  }

  @Test
  fun `a status and a language change in a row end in the last state`() {
    app.store(WidgetState.NoNext(0))
    val host = host()
    host.start("Last workout today")

    // The first refresh reads the older state and is still busy when the second one is sent.
    val slowLoads = AtomicInteger()
    val release = CompletableDeferred<Unit>()
    app.load = {
      slowLoads.incrementAndGet()
      release.await()
      WidgetSnapshot(runningWorkout(title = "Outdated title"))
    }
    val first = host.updateAsync()
    host.settle()
    app.store(runningWorkout())
    RuntimeEnvironment.setQualifiers("+ru")
    val second = host.updateAsync()
    host.settle()
    release.complete(Unit)
    host.finish(first)
    host.finish(second)

    host.assertShows(WORKOUT_TITLE)
    host.assertShows("Продолжить")
    // A late result of the first refresh must not replace the last state.
    host.settle()
    assertTrue(WORKOUT_TITLE in host.texts(), "late refresh won: ${host.texts()}")
    assertFalse("Outdated title" in host.texts(), "late refresh won: ${host.texts()}")
  }

  /**
   * The old views fit the cell as long as nobody draws them again, so fitting alone proves nothing.
   * The updated widget must also equal the one that a new session draws at the new font scale.
   */
  private fun assertFitsAfterFontScaleChange(cell: DpSize) {
    app.store(runningWorkout())
    RuntimeEnvironment.setFontScale(2f)
    val fresh = host(cell)
    fresh.start("In progress")
    val expected = fresh.nodes()
    fresh.close()

    RuntimeEnvironment.setFontScale(1f)
    val host = host(cell)
    host.start("Continue")
    assertEquals(emptyList(), misfits(host, cell), "setup: the widget must fit at font scale 1")
    assertNotEquals(expected, host.nodes(), "setup: the font scale changes the widget")

    RuntimeEnvironment.setFontScale(2f)
    host.update()

    host.pumpUntil { host.nodes() == expected }
    assertEquals(expected, host.nodes(), "the widget was not drawn again at font scale 2")
    assertEquals(emptyList(), misfits(host, cell))
    assertTrue(host.texts().any { WORKOUT_TITLE.startsWith(it) }, "no title: ${host.texts()}")
  }

  private fun assertNewSessionFits(cell: DpSize) {
    RuntimeEnvironment.setFontScale(2f)
    app.store(runningWorkout())
    val host = host(cell)
    host.start("In progress")

    assertEquals(emptyList(), misfits(host, cell))
  }

  /**
   * Leaf views outside the 8 dp content padding, and views that cut their own text. Only the touch
   * layer over the whole widget is left out: it has no content to cut.
   */
  private fun misfits(host: LiveWidgetHost, cell: DpSize): List<RenderedNode> =
    host
      .nodes()
      .filter { it.leaf && !it.touchLayer && it.right > it.left && it.bottom > it.top }
      .filter { node ->
        node.left < PADDING_DP - TOLERANCE_DP ||
          node.top < PADDING_DP - TOLERANCE_DP ||
          node.right > cell.width.value - PADDING_DP + TOLERANCE_DP ||
          node.bottom > cell.height.value - PADDING_DP + TOLERANCE_DP ||
          node.cutText > TOLERANCE_DP
      }

  private companion object {
    const val PADDING_DP = 8f

    /** Rounding of dp to px at density 1. */
    const val TOLERANCE_DP = 1f
  }
}
