package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.label.remainingSpoken
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The phase before Start must read as "not started yet", not as a finished block, and the spoken
 * clock follows a comma so its first word stays lower case (run screen, Russian locale).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class RunPhaseLabelTest {
  @get:Rule val compose = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  /**
   * Every locale that defines both labels must keep them distinct; Russian used to repeat "Готово".
   */
  @Test
  fun `ready and finished differ in every locale defining both`() {
    val ready = Regex("""<string\s+name="run_phase_ready"[^>]*>([^<]+)</string>""")
    val finished = Regex("""<string\s+name="run_phase_finished"[^>]*>([^<]+)</string>""")
    val labels = mutableMapOf<String, Pair<String, String>>()
    File("src/main/res")
      .listFiles { file -> file.isDirectory && file.name.startsWith("values") }
      .orEmpty()
      .forEach { dir ->
        val xml =
          dir
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith(".xml") }
            .joinToString(separator = "") { it.readText() }
        val readyValue = ready.find(xml)?.groupValues?.get(1)?.trim()
        val finishedValue = finished.find(xml)?.groupValues?.get(1)?.trim()
        if (readyValue != null && finishedValue != null) {
          labels[dir.name] = readyValue to finishedValue
        }
      }
    assertTrue(
      labels.containsKey("values") && labels.containsKey("values-ru"),
      "expected at least the default and Russian locales",
    )
    labels.forEach { (locale, pair) ->
      assertFalse(
        pair.first == pair.second,
        "$locale: run_phase_ready must differ from run_phase_finished",
      )
    }
  }

  @Test
  fun `ru ready is Start and finished is Done`() {
    assertEquals("Старт", context.getString(R.string.run_phase_ready))
    assertEquals("Готово", context.getString(R.string.run_phase_finished))
  }

  /** The spoken phrases are inserted after a comma, so they must not start with a capital. */
  @Test
  fun `ru spoken timer phrases start lower case`() {
    listOf(
        CoreR.string.timer_ring_remaining,
        CoreR.string.timer_ring_remaining_seconds,
        CoreR.string.timer_ring_elapsed,
        CoreR.string.timer_ring_elapsed_seconds,
      )
      .forEach { id ->
        val text = context.getString(id)
        assertTrue(text.isNotEmpty() && text.first().isLowerCase(), "$text must start lower case")
      }
  }

  /** TalkBack hears the phase label, a comma, then the lower-cased remaining time. */
  @Test
  fun `ru spoken description reads Start then remaining`() {
    var spoken = ""
    var description = ""
    compose.setContent {
      spoken = remainingSpoken(15.minutes)
      description =
        stringResource(CoreR.string.timer_ring_description, phaseLabel(RunPhase.Ready), spoken)
    }
    assertEquals("осталось 15 минут 0 секунд", spoken)
    assertEquals("Старт, осталось 15 минут 0 секунд", description)
  }

  /** The new label fits the ring at double font on the narrowest window, on one line, unclipped. */
  @Test
  fun `ru ready phase fits the ring at double font on a narrow window`() {
    var phase: TextLayoutResult? = null
    compose.setContent { ReadyRing { phase = it } }
    compose.waitForIdle()
    val result = checkNotNull(phase)
    assertFalse(result.hasVisualOverflow, "ready phase caption is clipped")
    assertEquals(1, result.lineCount, "ready phase caption wrapped")
  }

  @Composable
  private fun ReadyRing(onPhaseLayout: (TextLayoutResult) -> Unit) {
    AppTheme {
      Surface {
        TimerRing(
          progress = 0f,
          remaining = 15.seconds,
          phaseLabel = phaseLabel(RunPhase.Ready),
          onPhaseLayout = onPhaseLayout,
        )
      }
    }
  }
}
