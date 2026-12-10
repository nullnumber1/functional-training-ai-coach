package com.nullnumber1.aifit.core.ui.component

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ENTRANCE_DURATION_MS
import com.nullnumber1.aifit.core.ui.theme.ENTRANCE_OFFSET
import com.nullnumber1.aifit.core.ui.theme.ENTRANCE_STAGGER_MS
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.core.ui.theme.entranceDelayMs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Timing, reduced motion and first-show contract of the staggered entrance. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EntranceTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `motion constants match the design spec`() {
    // Spec literals are the source of truth; production helpers must agree with them.
    assertEquals(STAGGER_MS, ENTRANCE_STAGGER_MS)
    assertEquals(DURATION_MS, ENTRANCE_DURATION_MS)
    assertEquals(OFFSET_DP, ENTRANCE_OFFSET.value)
    assertEquals(2 * STAGGER_MS, entranceDelayMs(2))
    assertEquals(5 * STAGGER_MS, entranceDelayMs(9))
  }

  @Test
  fun `third section starts hidden and settles after stagger and duration`() {
    compose.mainClock.autoAdvance = false
    compose.setContent { RenderEntrance() }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    assertEquals(0f, alpha(), 0f)
    assertTrue("expected a downward offset", translationY() > 0f)

    compose.mainClock.advanceTimeBy(settleMs(2))
    compose.waitForIdle()

    assertEquals(1f, alpha(), 0f)
    assertEquals(0f, translationY(), 0f)
  }

  @Test
  fun `a later section starts later than an earlier one`() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        Column {
          Box(Modifier.entrance(1).testTag(FIRST))
          Box(Modifier.entrance(2).testTag(SECOND))
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    // A frame after the first section's delay, but before the second one's.
    compose.mainClock.advanceTimeBy(STAGGER_MS + 40L)
    compose.waitForIdle()

    assertTrue("first section did not start", alpha(FIRST) > 0f)
    assertEquals("second section started too early", 0f, alpha(SECOND), 0f)
  }

  @Test
  fun `system animation scale zero shows the section immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    // Manual clock: an accidental animation must stay visible as alpha 0 in the first frame.
    compose.mainClock.autoAdvance = false
    compose.setContent { RenderEntrance() }
    compose.waitForIdle()

    assertEquals(0f, animatorDurationScale(resolver), 0f)
    assertEquals(1f, alpha(), 0f)
    assertEquals(0f, translationY(), 0f)
  }

  @Test
  fun `restored screen does not replay the entrance`() {
    var animations = 0
    val restoration = StateRestorationTester(compose)
    restoration.setContent { RenderEntrance { animations++ } }
    compose.waitForIdle()
    assertEquals(1, animations)
    assertEquals(1f, alpha(), 0f)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    // The observer counts animations actually started, independent of the virtual clock.
    assertEquals("entrance replayed after restore", 1, animations)
    assertEquals(1f, alpha(), 0f)
    assertEquals(0f, translationY(), 0f)
  }

  @Test
  fun `the rising offset never moves a neighbouring section`() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        Column {
          Box(Modifier.entrance(2).testTag(TAG))
          Box(Modifier.testTag(NEIGHBOUR))
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    val before = compose.onNodeWithTag(NEIGHBOUR).fetchSemanticsNode().boundsInRoot.top

    compose.mainClock.advanceTimeBy(settleMs(2))
    compose.waitForIdle()
    val after = compose.onNodeWithTag(NEIGHBOUR).fetchSemanticsNode().boundsInRoot.top

    assertEquals(before, after, 0f)
  }

  @Composable
  private fun RenderEntrance(onAnimate: (() -> Unit)? = null) {
    AppTheme { Box(Modifier.entranceWithObserver(index = 2, onAnimate).testTag(TAG)) }
  }

  private fun alpha(tag: String = TAG): Float =
    checkNotNull(compose.onNodeWithTag(tag).fetchSemanticsNode().config[EntranceSemantics.Alpha])

  private fun translationY(): Float =
    checkNotNull(
      compose.onNodeWithTag(TAG).fetchSemanticsNode().config[EntranceSemantics.TranslationY],
    )

  private fun settleMs(index: Int): Long = (index * STAGGER_MS + DURATION_MS).toLong()

  private companion object {
    const val STAGGER_MS = 80
    const val DURATION_MS = 400
    const val OFFSET_DP = 40f
    const val TAG = "entrance section"
    const val FIRST = "first section"
    const val SECOND = "second section"
    const val NEIGHBOUR = "entrance neighbour"
  }
}
