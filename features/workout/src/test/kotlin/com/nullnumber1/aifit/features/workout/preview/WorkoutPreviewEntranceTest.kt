package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.workout.model.BlockUi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Preview header, coach note and each block island enter in that order. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewEntranceTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `coach note starts hidden and settles after its stagger`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertEquals(4, alphas.size)
    assertEquals(0f, alphas[1], 0f)

    compose.mainClock.advanceTimeBy(SETTLE_SECOND_MS)
    compose.waitForIdle()

    assertEquals(1f, entranceAlphas()[1], 0f)
  }

  @Test
  fun `system animation scale zero shows every section immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    compose.mainClock.autoAdvance = false
    setContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertEquals(4, alphas.size)
    assertTrue("animated despite reduced motion: $alphas", alphas.all { it == 1f })
  }

  private fun setContent() {
    compose.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            content(),
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            rememberTextFieldState(),
            {},
            {},
          )
        }
      }
    }
  }

  private fun content() =
    PreviewUiState.Content(
      title = "Full body strength",
      rationale = "Push and pull in balance.",
      estimatedMinutes = 45,
      blocks = listOf(block(0, BlockKind.Warmup), block(1, BlockKind.Strength)),
      feedback = "",
      reworking = false,
      reworkError = null,
    )

  private fun block(index: Int, kind: BlockKind) =
    BlockUi(
      index = index,
      kind = kind,
      format = BlockFormat.Sets,
      timer = TimerSpec(null, null, null, null, null, null),
      items = emptyList(),
      note = null,
      completed = false,
      locked = false,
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
    const val SETTLE_SECOND_MS = 80L + 400L + 16L
  }
}
