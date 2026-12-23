package com.nullnumber1.aifit.core.ui.label

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Russian captions of block timers: the interval of an EMOM block is the length of a round (#713).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h1400dp-xxhdpi")
class RussianTimerPartsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `an emom interval is per round`() {
    val texts = read { INTERVALS.map { spokenParts(BlockFormat.Emom, emom(it)) } }

    assertEquals(CAPTIONS.map { listOf("10 раундов", it) }, texts)
  }

  @Test
  fun `an emom without an interval shows only the rounds`() {
    val texts = read { spokenParts(BlockFormat.Emom, emom(null)) }

    assertEquals(listOf("10 раундов"), texts)
  }

  @Test
  fun `the captions of the other formats stay the same`() {
    val intervals = NO_TIMER.copy(workSec = 40, restSec = 20, rounds = 8)
    val texts = read {
      listOf(
        spokenParts(BlockFormat.Amrap, NO_TIMER.copy(durationSec = 720)),
        spokenParts(BlockFormat.ForTime, NO_TIMER.copy(timeCapSec = 1200)),
        spokenParts(BlockFormat.Intervals, intervals),
        spokenParts(BlockFormat.Tabata, intervals),
      )
    }

    val captions = listOf("8 раундов", "40 с работы", "20 с отдыха")
    assertEquals(listOf(listOf("12 мин"), listOf("20 мин лимит"), captions, captions), texts)
  }

  @Test
  fun `the block header speaks the same captions`() {
    showHeaders()

    val spoken =
      compose
        .onAllNodes(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.ContentDescription].joinToString() }
    assertEquals(CAPTIONS, spoken.map { it.substringAfter("10 раундов, ") })
  }

  @Test fun `the header fits a normal window`() = assertHeadersFit()

  @Test
  @Config(qualifiers = "ru-w411dp-h2400dp-xxhdpi", fontScale = 2f)
  fun `the header fits a normal window at double font`() = assertHeadersFit()

  @Test
  @Config(qualifiers = "ru-w320dp-h1800dp-xxhdpi")
  fun `the header fits a narrow window`() = assertHeadersFit()

  @Test
  @Config(qualifiers = "ru-w320dp-h2400dp-xxhdpi", fontScale = 2f)
  fun `the header fits a narrow window at double font`() = assertHeadersFit()

  private fun assertHeadersFit() {
    showHeaders()
    compose.assertLayoutInvariants(compose.onRoot(useUnmergedTree = true))
  }

  private fun showHeaders() {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            INTERVALS.forEach { interval ->
              BlockHeader(
                BlockKind.Metcon,
                BlockFormat.Emom,
                timerParts(BlockFormat.Emom, emom(interval)),
              )
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun <T : Any> read(value: @Composable () -> T): T {
    lateinit var result: T
    compose.setContent { result = value() }
    compose.waitForIdle()
    return result
  }

  @Composable
  private fun spokenParts(format: BlockFormat, timer: TimerSpec): List<String> =
    timerParts(format, timer).map { it.spoken() }

  private fun emom(intervalSec: Int?) = NO_TIMER.copy(intervalSec = intervalSec, rounds = 10)

  private companion object {
    val NO_TIMER = TimerSpec(null, null, null, null, null, null)
    val INTERVALS = listOf(40, 60, 90, 120)
    val CAPTIONS =
      listOf("40 с на раунд", "1 мин на раунд", "1 мин 30 с на раунд", "2 мин на раунд")
  }
}
