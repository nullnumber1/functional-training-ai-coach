package com.nullnumber1.aifit.features.checkin.today

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The entrance belongs to the screen, not to a particular error state of it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayEntranceTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `dismissing the error banner does not replay the entrance`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    var error by mutableStateOf<GenerationErrorKind?>(GenerationErrorKind.Offline)
    compose.setContent {
      AppTheme {
        Surface { TodayScreen(ready(error), {}, {}, {}, {}, {}) }
      }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.waitForIdle()
    val settled = entranceAlphas()
    assertTrue("no entrance sections found", settled.size >= 4)
    assertTrue("sections did not settle: $settled", settled.all { it == 1f })

    error = null
    compose.waitForIdle()
    // Check right after the recomposition: a replay would be at alpha 0 during its stagger.
    compose.mainClock.advanceTimeByFrame()
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()

    val after = entranceAlphas()
    // The banner was the extra entrance; the four persistent sections must stay final.
    assertEquals(settled.size - 1, after.size)
    assertTrue("entrance replayed after dismiss: $after", after.all { it == 1f })
  }

  private fun ready(error: GenerationErrorKind?) =
    TodayUiState.Ready(
      NextWorkoutUi(
        "synthetic-workout",
        "Air Runner Intervals",
        45,
        listOf(
          BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3),
          BlockLine(BlockKind.Strength, BlockFormat.Sets, 2),
        ),
        false,
      ),
      3,
      false,
      error,
      DayPart.Evening,
    )

  private fun entranceAlphas(): List<Float> {
    val values = mutableListOf<Float>()
    fun visit(node: SemanticsNode) {
      if (EntranceSemantics.Alpha in node.config) values += node.config[EntranceSemantics.Alpha]
      node.children.forEach { visit(it) }
    }
    visit(compose.onRoot().fetchSemanticsNode())
    return values
  }

  private companion object {
    // Long enough for the highest section index (stagger plus duration) to settle.
    const val SETTLE_MS = 2_000L
  }
}
