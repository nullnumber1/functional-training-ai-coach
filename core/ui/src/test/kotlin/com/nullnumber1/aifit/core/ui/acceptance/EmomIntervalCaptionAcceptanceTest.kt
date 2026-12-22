package com.nullnumber1.aifit.core.ui.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EMOM_PHONE = "w411dp-h891dp-xxhdpi"
private const val EMOM_NARROW = "w320dp-h891dp-xxhdpi"

/** Acceptance tests of #713: the interval of an EMOM block is the length of one round. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-$EMOM_PHONE")
class EmomIntervalCaptionAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var timer by mutableStateOf(emom(60))
  private var format by mutableStateOf(BlockFormat.Emom)
  private var parts = emptyList<DosePart>()

  @Test
  fun `the Russian interval is per round`() {
    show()

    assertInterval(40, "40 с на раунд")
    assertInterval(60, "1 мин на раунд")
    assertInterval(90, "1 мин 30 с на раунд")
    assertInterval(120, "2 мин на раунд")
  }

  @Test
  fun `the Russian block header says per round and never per side`() {
    show()

    val intervals =
      mapOf(
        40 to "40 с на раунд",
        60 to "1 мин на раунд",
        90 to "1 мин 30 с на раунд",
        120 to "2 мин на раунд",
      )
    intervals.forEach { (seconds, expected) ->
      change(BlockFormat.Emom, emom(seconds))
      val spoken = spokenHeader()
      assertTrue(spoken.endsWith("10 раундов, $expected"), "the header of $seconds s: \"$spoken\"")
      val words = everyWord()
      assertTrue(words.any { "на раунд" in it }, "no caption on the screen: $words")
      assertFalse(words.any { "сторон" in it }, "a side in $words")
    }
  }

  @Test
  @Config(qualifiers = "en-$EMOM_PHONE")
  fun `the English interval does not change`() {
    show()

    assertInterval(40, "40 s each")
    assertInterval(60, "1 min each")
    assertInterval(90, "1 min 30 s each")
    assertTrue(spokenHeader().endsWith("10 rounds, 1 min 30 s each"), spokenHeader())
  }

  @Test
  fun `the other Russian captions do not change`() {
    show()

    assertOthers(
      amrap = listOf("12 мин"),
      cap = listOf("20 мин лимит"),
      intervals = listOf("8 раундов", "40 с работы", "20 с отдыха"),
      tabata = listOf("8 раундов", "20 с работы", "10 с отдыха"),
    )
  }

  @Test
  @Config(qualifiers = "en-$EMOM_PHONE")
  fun `the other English captions do not change`() {
    show()

    assertOthers(
      amrap = listOf("12 min"),
      cap = listOf("20 min cap"),
      intervals = listOf("8 rounds", "40 s work", "20 s rest"),
      tabata = listOf("8 rounds", "20 s work", "10 s rest"),
    )
  }

  @Test
  fun `an EMOM without an interval shows only its rounds`() {
    timer = emom(null)
    show()

    assertEquals(listOf("10 раундов"), parts.map { it.spoken() })
    assertTrue(spokenHeader().endsWith(", 10 раундов"), spokenHeader())
  }

  @Test fun `the Russian header fits a phone`() = assertHeaderFits()

  @Test
  @Config(fontScale = 2f)
  fun `the Russian header fits a phone at double font`() = assertHeaderFits()

  @Test
  @Config(qualifiers = "ru-$EMOM_NARROW")
  fun `the Russian header fits a narrow window`() = assertHeaderFits()

  @Test
  @Config(qualifiers = "ru-$EMOM_NARROW", fontScale = 2f)
  fun `the Russian header fits a narrow window at double font`() = assertHeaderFits()

  private fun assertHeaderFits() {
    show()

    listOf(40, 60, 90).forEach { seconds ->
      change(BlockFormat.Emom, emom(seconds))
      val words = everyWord()
      assertTrue(words.any { "на раунд" in it }, "no caption for $seconds s: $words")
      compose.assertLayoutInvariants(compose.onRoot())
    }
  }

  private fun assertInterval(seconds: Int, expected: String) {
    change(BlockFormat.Emom, emom(seconds))
    assertEquals(expected, parts.last().spoken(), "the interval of $seconds s")
  }

  private fun assertOthers(
    amrap: List<String>,
    cap: List<String>,
    intervals: List<String>,
    tabata: List<String>,
  ) {
    assertParts(BlockFormat.Amrap, TimerSpec(720, null, null, null, null, null), amrap)
    assertParts(BlockFormat.ForTime, TimerSpec(null, 1200, null, null, null, null), cap)
    assertParts(BlockFormat.Intervals, TimerSpec(null, null, null, 40, 20, 8), intervals)
    assertParts(BlockFormat.Tabata, TimerSpec(null, null, null, 20, 10, 8), tabata)
  }

  private fun assertParts(shown: BlockFormat, spec: TimerSpec, expected: List<String>) {
    change(shown, spec)
    assertEquals(expected, parts.map { it.spoken() }, "$shown")
  }

  private fun change(shown: BlockFormat, spec: TimerSpec) {
    compose.runOnIdle {
      format = shown
      timer = spec
    }
    compose.waitForIdle()
  }

  private fun show() {
    compose.setContent {
      AppTheme {
        Surface {
          val current = timerParts(format, timer)
          parts = current
          BlockHeader(BlockKind.Metcon, format, current)
        }
      }
    }
    compose.waitForIdle()
  }

  private fun spokenHeader(): String {
    val header = compose.onNode(isHeading()).fetchSemanticsNode()
    return header.config[SemanticsProperties.ContentDescription].first()
  }

  /** Every shown and spoken text of the screen. */
  private fun everyWord(): List<String> =
    compose.onNode(isRoot(), useUnmergedTree = true).fetchSemanticsNode().words()

  private fun SemanticsNode.words(): List<String> {
    val shown = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val spoken = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    return shown + spoken + children.flatMap { it.words() }
  }

  private companion object {
    fun emom(seconds: Int?): TimerSpec =
      TimerSpec(
        durationSec = null,
        timeCapSec = null,
        intervalSec = seconds,
        workSec = null,
        restSec = null,
        rounds = 10,
      )
  }
}
