package com.nullnumber1.aifit.acceptance

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val LIVE_TITLE = "Upper strength and row intervals"
private const val NO_WORKOUTS_EN = "No workouts yet"
private const val NO_WORKOUTS_RU = "Тренировок пока нет"
private const val SESSION_END_MS = 8_000L
private const val CUT_LOAD_MS = 15_000L
private const val CHANGES = 5

/**
 * Acceptance tests of #721: a pinned widget of the running app follows the language and the font
 * scale. The platform reports both to the application as a configuration change; nothing else asks
 * the widget to refresh.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class LiveWidgetConfigurationAcceptanceTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  private val pinned = mutableListOf<LivePinnedWidget>()

  @AfterTest fun closeWidgets() = pinned.forEach { it.close() }

  @Test
  fun `a live 4x2 widget follows the language`() = assertFollowsLanguage(DpSize(360.dp, 217.dp))

  @Test
  fun `a live 2x2 widget without a workout follows the language`() =
    assertFollowsLanguage(DpSize(180.dp, 217.dp))

  @Test fun `a live 2x2 widget follows the font scale`() = assertFollowsFont(DpSize(180.dp, 217.dp))

  @Test fun `a live 3x2 widget follows the font scale`() = assertFollowsFont(DpSize(270.dp, 217.dp))

  @Test fun `a live 4x2 widget follows the font scale`() = assertFollowsFont(DpSize(360.dp, 217.dp))

  /** The session has five seconds left and the widget state is still being read when it ends. */
  @Test
  fun `a language change is not lost when the session ends before it is drawn`() {
    val widget = pin()
    widget.start(NO_WORKOUTS_EN)
    val disk = CompletableDeferred<Unit>()
    val reads = AtomicInteger()
    val cut = AtomicBoolean()
    widget.context.beforeLoad = {
      reads.incrementAndGet()
      try {
        disk.await()
      } finally {
        if (!disk.isCompleted) cut.set(true)
      }
    }

    changeLanguage("ru")
    assertTrue(widget.pumpUntil { reads.get() > 0 }, "setup: the change is not read")
    widget.setDeviceIdle(true)
    widget.pumpUntil(CUT_LOAD_MS) { cut.get() }
    widget.setDeviceIdle(false)
    disk.complete(Unit)

    widget.assertShows(NO_WORKOUTS_RU, "a session that ended early")
  }

  @Test
  fun `a language change after the end of the session refreshes the widget`() {
    val widget = pin()
    widget.start(NO_WORKOUTS_EN)
    widget.setDeviceIdle(true)
    widget.pumpUntil(SESSION_END_MS) { false }
    widget.setDeviceIdle(false)

    changeLanguage("ru")

    widget.assertShows(NO_WORKOUTS_RU, "a change without a session")
  }

  @Test
  fun `one change of both does not start endless renders`() {
    val widget = pin()
    widget.start(NO_WORKOUTS_EN)

    changeLanguage("ru")
    changeFontScale(2f)
    widget.assertShows(NO_WORKOUTS_RU, "the change")

    widget.assertQuiet()
  }

  @Test
  fun `a process started after the change shows the new language`() {
    RuntimeEnvironment.setQualifiers("+ru")

    pin().start(NO_WORKOUTS_RU)
  }

  @Test
  fun `the language and then the font scale changed during the first refresh both arrive`() {
    RuntimeEnvironment.setQualifiers("+ru")
    RuntimeEnvironment.setFontScale(2f)
    val expected = drawnFresh(DpSize(360.dp, 217.dp), NO_WORKOUTS_RU)
    changeFontScale(1f)
    changeLanguage("en")
    val widget = pin()
    widget.start(NO_WORKOUTS_EN)
    val disk = CompletableDeferred<Unit>()
    val reads = AtomicInteger()
    widget.context.beforeLoad = {
      reads.incrementAndGet()
      disk.await()
    }

    changeLanguage("ru")
    assertTrue(widget.pumpUntil { reads.get() > 0 }, "setup: the first refresh does not run")
    changeFontScale(2f)
    widget.settle()
    disk.complete(Unit)

    widget.assertDrawn(expected, "both changes")
    widget.settle()
    widget.assertDrawn(expected, "both changes, after a late refresh")
  }

  @Test
  fun `a workout deleted together with a language change leaves the new language`() {
    val id = storeWorkout()
    val widget = pin()
    widget.start(LIVE_TITLE)

    runBlocking { app.graph.workouts.delete(id) }
    changeLanguage("ru")

    widget.assertShows(NO_WORKOUTS_RU, "the deletion")
    widget.settle()
    widget.assertShows(NO_WORKOUTS_RU, "the deletion, after a late refresh")
    assertFalse(LIVE_TITLE in widget.texts(), "the deleted workout: ${widget.texts()}")
  }

  /** The device check of the ticket in short: several changes in one session. */
  private fun assertFollowsLanguage(cell: DpSize) {
    val widget = pin(cell)
    widget.start(NO_WORKOUTS_EN)

    repeat(CHANGES) { change ->
      val russian = change % 2 == 0
      changeLanguage(if (russian) "ru" else "en")
      widget.assertShows(if (russian) NO_WORKOUTS_RU else NO_WORKOUTS_EN, "change ${change + 1}")
      widget.settle()
    }
  }

  /**
   * The old views fit the cell while nobody draws them again, so the widget is compared with one
   * that a new session draws at the same font scale.
   */
  private fun assertFollowsFont(cell: DpSize) {
    storeWorkout()
    RuntimeEnvironment.setFontScale(2f)
    val large = drawnFresh(cell, LIVE_TITLE)
    changeFontScale(1f)
    val widget = pin(cell)
    widget.start(LIVE_TITLE)
    val normal = widget.views()
    assertNotEquals(large, normal, "setup: the font scale changes the widget")

    repeat(CHANGES) { change ->
      val grow = change % 2 == 0
      changeFontScale(if (grow) 2f else 1f)
      widget.assertDrawn(if (grow) large else normal, "change ${change + 1}")
      widget.assertInsidePadding("change ${change + 1}")
      widget.settle()
    }
  }

  /** What a new session draws in the configuration of this moment. */
  private fun drawnFresh(cell: DpSize, text: String): List<PinnedView> {
    val fresh = pin(cell)
    fresh.start(text)
    fresh.close()
    return fresh.views()
  }

  private fun pin(cell: DpSize = DpSize(360.dp, 217.dp)): LivePinnedWidget =
    LivePinnedWidget(app, cell).also { pinned += it }

  private fun changeLanguage(language: String) {
    RuntimeEnvironment.setQualifiers("+$language")
    app.onConfigurationChanged(Configuration(app.resources.configuration))
  }

  private fun changeFontScale(scale: Float) {
    RuntimeEnvironment.setFontScale(scale)
    app.onConfigurationChanged(Configuration(app.resources.configuration))
  }

  private fun storeWorkout(): String = runBlocking {
    app.graph.workouts.createGenerated(livePlan, null, 1, ruleTime)
  }

  private companion object {
    val livePlan =
      WorkoutPlan(
        title = LIVE_TITLE,
        rationale = "Synthetic rationale.",
        estimatedMinutes = 45,
        blocks = listOf(BlockKind.Warmup, BlockKind.Strength, BlockKind.Metcon).map(::block),
      )

    fun block(kind: BlockKind) =
      Block(
        kind = kind,
        format = BlockFormat.Sets,
        timer = TimerSpec(null, null, null, null, null, null),
        items = listOf(Item("Barbell_Squat", null, 3, 8, null, null, null, null, 90, null)),
        note = null,
      )
  }
}
