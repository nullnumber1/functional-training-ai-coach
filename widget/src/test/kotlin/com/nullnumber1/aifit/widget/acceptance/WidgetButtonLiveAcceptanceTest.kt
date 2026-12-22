package com.nullnumber1.aifit.widget.acceptance

import androidx.compose.ui.unit.DpSize
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.WidgetState
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #636: a pinned widget keeps the button while its workout comes and goes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-420dpi", application = LiveWidgetApp::class)
class WidgetButtonLiveAcceptanceTest {
  private val app: LiveWidgetApp
    get() = ApplicationProvider.getApplicationContext()

  private var openHost: LiveWidgetHost? = null

  @AfterTest
  fun closeHost() {
    openHost?.close()
  }

  @Test
  fun `a deleted and a new workout keep the gap and the button in a 2x2 cell`() =
    assertKeepsButton(twoByTwo)

  @Test
  fun `a deleted and a new workout keep the gap and the button in a 4x2 cell`() =
    assertKeepsButton(fourByTwo)

  private fun assertKeepsButton(cell: DpSize) {
    app.store(sceneWorkout(ENGLISH_TITLE, inProgress = true))
    val host = LiveWidgetHost(app, cell).also { openHost = it }
    host.start("Continue")
    val problems = mutableListOf<String>()
    fun check(step: String) {
      val scene = assertNotNull(host.scene(), "setup: no views")
      runCatching { scene.assertButton(step) }.onFailure { problems += "${it.message}" }
    }

    check("started workout")
    show(host, WidgetState.NoNext(4), "Last workout", "Generate")
    check("deleted workout")
    show(host, WidgetState.NoNext(null), "No workouts yet", "Generate")
    check("no completed workout")
    show(host, sceneWorkout("Row"), "Row", "Start")
    check("new workout")
    if (problems.isNotEmpty()) throw AssertionError(problems.joinToString("\n"))
  }

  private fun show(host: LiveWidgetHost, state: WidgetState, text: String, action: String) {
    app.store(state)
    host.update()
    val shown = host.pumpUntil {
      host.texts().any { it.startsWith(text) } && action in host.texts()
    }
    if (!shown) throw AssertionError("setup: no $text with $action in ${host.texts()}")
  }
}
