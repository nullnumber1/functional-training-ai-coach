package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The suggestion and the exercise list enter as two sections; rows inside them do not animate. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogEntranceTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `exercise section starts hidden and settles after its stagger`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertTrue("suggestion and exercise section must both animate: $alphas", alphas.size >= 2)
    assertEquals(0f, alphas[0], 0f)
    assertEquals(0f, alphas[1], 0f)

    compose.mainClock.advanceTimeBy(SETTLE_SECOND_MS)
    compose.waitForIdle()

    val settled = entranceAlphas()
    assertEquals(1f, settled[0], 0f)
    assertEquals(1f, settled[1], 0f)
  }

  @Test
  fun `exercise island enters together with its background`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    val sample = sampleCatalogContent()
    setContent { sample.copy(rows = sample.rows.take(1), suggestions = emptyList()) }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.mainClock.advanceTimeBy(MID_ENTRANCE_MS)

    // A graphics layer does not move layout bounds: semantics and layoutInfo look animated in
    // both modifier orders. Only the pixels show whether the tile's fill is inside the layer.
    val mid = tileBackground()
    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.waitForIdle()
    val settled = tileBackground()

    assertTrue(
      "island background must animate with the tile: mid=$mid settled=$settled",
      mid.distanceTo(settled) > MIN_BACKGROUND_CHANGE,
    )
  }

  @Test
  fun `system animation scale zero shows every section immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    compose.mainClock.autoAdvance = false
    setContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertTrue("every section must be visible: $alphas", alphas.size >= 2)
    assertTrue("animated despite reduced motion: $alphas", alphas.all { it == 1f })
  }

  @Test
  fun `clearing an empty filter result does not replay the exercise entrance`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    val initial = sampleCatalogContent()
    var state by mutableStateOf(initial)
    setContent { state }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.mainClock.advanceTimeBy(SETTLE_SECOND_MS)
    compose.waitForIdle()
    assertEquals(1f, entranceAlphas()[1], 0f)

    state = initial.copy(rows = emptyList())
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
    // The empty body is static: only the suggestion still carries an entrance.
    assertEquals(1, entranceAlphas().size)

    state = initial
    compose.waitForIdle()
    // Check right after the rows return: a replay would be hidden by its stagger.
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()

    val alphas = entranceAlphas()
    assertTrue("suggestion and exercise section must both be present: $alphas", alphas.size >= 2)
    assertEquals("exercise section replayed after the filter was cleared", 1f, alphas[1], 0f)
  }

  @Test
  fun `first show with empty rows has no animated section`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    val empty = sampleCatalogContent().copy(rows = emptyList(), suggestions = emptyList())
    setContent { empty }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    // No entrance modifier is applied, so every visible element is at its default alpha of 1.
    assertTrue("empty state must not be animated", entranceAlphas().isEmpty())
  }

  private fun setContent(state: () -> CatalogUiState.Content = { sampleCatalogContent() }) {
    compose.setContent {
      AppTheme {
        Surface {
          CatalogContent(state(), {}, {}, {}, {}, {}, {}, {})
        }
      }
    }
  }

  // Rows share the section's entrance modifier, so only the section's own alpha is asserted here:
  // that is enough to prove "shown" survived an empty filter result at any screen size.
  private fun entranceAlphas(): List<Float> {
    val values = mutableListOf<Float>()
    fun visit(node: SemanticsNode) {
      if (EntranceSemantics.Alpha in node.config) values += node.config[EntranceSemantics.Alpha]
      node.children.forEach { visit(it) }
    }
    visit(compose.onRoot().fetchSemanticsNode())
    return values
  }

  /** Pixel in the row's left margin: only the island's background is drawn there. */
  private fun tileBackground(): Color {
    val bitmap = compose.onNodeWithTag(EXERCISE_ROW_TAG).captureToImage().asAndroidBitmap()
    return Color(bitmap.getPixel(2, bitmap.height / 2))
  }

  private fun Color.distanceTo(other: Color): Float =
    abs(red - other.red) +
      abs(green - other.green) +
      abs(blue - other.blue) +
      abs(alpha - other.alpha)

  private companion object {
    const val MIN_BACKGROUND_CHANGE = 0.02f
    const val MID_ENTRANCE_MS = 16L
    const val SETTLE_MS = 500L
    const val SETTLE_SECOND_MS = 80L + 400L + 16L
  }
}
