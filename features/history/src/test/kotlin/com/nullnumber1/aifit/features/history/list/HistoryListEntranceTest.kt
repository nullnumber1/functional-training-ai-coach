package com.nullnumber1.aifit.features.history.list

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.component.EntranceSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Only the first three months enter; the header and the rows of a month share one reveal. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryListEntranceTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `second month starts hidden and settles after its stagger`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setContent(twoMonths())
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    // Each month contributes its header and its single row, both carrying the same reveal.
    val alphas = entranceAlphas()
    assertEquals(4, alphas.size)
    assertEquals(0f, alphas[2], 0f)
    assertEquals(0f, alphas[3], 0f)

    compose.mainClock.advanceTimeBy(SETTLE_SECOND_MS)
    compose.waitForIdle()

    val settled = entranceAlphas()
    assertTrue("month did not settle: $settled", settled.all { it == 1f })
  }

  @Test
  fun `only the first three months carry an entrance`() {
    // Reduced motion keeps every revealed node at alpha 1, so the presence of the entrance
    // semantics is a stable seam while the lazy list scrolls the later months into view.
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    setContent(tenMonths())

    (1..3).forEach { month ->
      assertTrue("month $month must animate", hasEntrance(headerTitle(month)))
    }
    compose.onNode(hasScrollAction()).performScrollToNode(hasText(headerTitle(10)))
    compose.waitForIdle()
    assertFalse("tenth month must not animate", hasEntrance(headerTitle(10)))
  }

  @Test
  fun `history island enters together with its background`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setContent(twoMonths())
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
  fun `system animation scale zero shows every month immediately`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    compose.mainClock.autoAdvance = false
    setContent(twoMonths())
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    val alphas = entranceAlphas()
    assertEquals(4, alphas.size)
    assertTrue("animated despite reduced motion: $alphas", alphas.all { it == 1f })
  }

  private fun setContent(rows: List<HistoryRowUi>) {
    compose.setContent {
      AppTheme {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = HistoryListUiState.Content(rows),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  // The reveal sits on the header wrapper, while the matcher finds its Text child.
  private fun hasEntrance(title: String): Boolean =
    generateSequence(compose.onNodeWithText(title).fetchSemanticsNode()) { it.parent }
      .take(3)
      .any { EntranceSemantics.Alpha in it.config }

  private fun headerTitle(month: Int) = LocalDate.of(2026, month, 1).format(HEADER_FORMAT)

  private fun twoMonths() =
    listOf(
      row("dec", LocalDate.of(2026, 12, 3)),
      row("nov", LocalDate.of(2026, 11, 3)),
    )

  private fun tenMonths() = (1..10).map { month -> row("m$month", LocalDate.of(2026, month, 1)) }

  private fun row(id: String, date: LocalDate) =
    HistoryRowUi(
      id,
      date,
      "Morning strength",
      45,
      listOf(BlockKind.Strength),
      null,
      WorkoutStatus.Completed,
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

  /** Pixel in the row's left margin: only the island's background is drawn there. */
  private fun tileBackground(): Color {
    val bitmap = compose.onAllNodesWithTag(HISTORY_ROW_TAG)[0].captureToImage().asAndroidBitmap()
    return Color(bitmap.getPixel(2, bitmap.height / 2))
  }

  private fun Color.distanceTo(other: Color): Float =
    abs(red - other.red) +
      abs(green - other.green) +
      abs(blue - other.blue) +
      abs(alpha - other.alpha)

  private companion object {
    val HEADER_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    const val MIN_BACKGROUND_CHANGE = 0.02f
    const val MID_ENTRANCE_MS = 16L
    const val SETTLE_MS = 500L
    const val STAGGER_MS = 80L
    const val DURATION_MS = 400L
    const val FRAME_MS = 16L
    const val SETTLE_SECOND_MS = STAGGER_MS + DURATION_MS + FRAME_MS
  }
}
