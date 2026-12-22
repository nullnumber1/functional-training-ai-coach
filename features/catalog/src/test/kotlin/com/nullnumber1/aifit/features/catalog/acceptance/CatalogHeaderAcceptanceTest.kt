package com.nullnumber1.aifit.features.catalog.acceptance

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.catalog.R
import com.nullnumber1.aifit.features.catalog.list.CatalogContent
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.EXERCISES_LIST_TAG
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val TOLERANCE_PX = 1f
private const val SWIPES = 3
private const val ROWS = 40
private const val OPENED_EXERCISE = "Synthetic exercise"

/** Acceptance tests of #667 on Exercises. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CatalogHeaderAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val manyRows: CatalogUiState.Content =
    sampleCatalogContent().let { sample ->
      val row = sample.rows.first()
      sample.copy(
        rows = List(ROWS) { row.copy(id = "synthetic_$it", name = "Exercise $it") },
        suggestions = emptyList(),
      )
    }
  private var state: CatalogUiState by mutableStateOf(manyRows)
  private var exerciseOpen by mutableStateOf(false)

  private val stage by lazy {
    HeaderStage(compose) {
      val screens = rememberSaveableStateHolder()
      if (exerciseOpen) {
        screens.SaveableStateProvider("exercise") { Text(OPENED_EXERCISE) }
      } else {
        screens.SaveableStateProvider("list") {
          CatalogContent(
            state = state,
            onQuery = {},
            onTogglePattern = {},
            onToggleEquipment = {},
            onClearFilters = {},
            onOpen = {},
            onConfirm = {},
            onRetry = {},
          )
        }
      }
    }
  }

  @Test
  fun `a collapsed header stays collapsed when the font and the language change`() {
    assertStaysCollapsed(HeaderLook.Small, HeaderLook.Large)
  }

  @Test
  fun `a collapsed header stays collapsed when the font gets smaller again`() {
    assertStaysCollapsed(HeaderLook.Large, HeaderLook.Small)
  }

  @Test
  fun `an expanded header stays expanded when the font and the language change`() {
    val (expanded, _) = headerEnds(HeaderLook.Large)

    stage.open(HeaderLook.Small)
    stage.recreate(HeaderLook.Large)

    assertHeader(expanded, "expanded header")
  }

  @Test
  fun `the header is collapsed after Back from an exercise where the font changed`() {
    val (_, collapsed) = headerEnds(HeaderLook.Large)
    stage.open(HeaderLook.Small)
    collapse()

    compose.runOnIdle { exerciseOpen = true }
    compose.onNodeWithText(OPENED_EXERCISE).assertIsDisplayed()
    stage.recreate(HeaderLook.Large)
    compose.runOnIdle { exerciseOpen = false }

    assertHeader(collapsed, "collapsed header")
  }

  @Test
  fun `a list restored through loading starts at the top with an expanded header`() {
    val (expanded, _) = headerEnds(HeaderLook.Small)
    stage.open(HeaderLook.Small)
    dragHeaderUp()
    assertTrue(headerEnd() < expanded - TOLERANCE_PX, "setup: the drag collapses the header")

    compose.runOnIdle { state = CatalogUiState.Loading }
    stage.recreate(HeaderLook.Small)
    compose.runOnIdle { state = manyRows }

    assertHeader(expanded, "expanded header")
    compose.onNodeWithText(manyRows.rows.first().name).assertIsDisplayed()
  }

  @Test
  fun `the header expands when a filter leaves one exercise after the change`() {
    val (expanded, _) = headerEnds(HeaderLook.Large)
    stage.open(HeaderLook.Small)
    collapse()
    stage.recreate(HeaderLook.Large)

    compose.runOnIdle { state = manyRows.copy(rows = manyRows.rows.take(1)) }

    assertHeader(expanded, "expanded header")
    compose.onNodeWithText(manyRows.rows.first().name).assertIsDisplayed()
  }

  private fun assertStaysCollapsed(from: HeaderLook, to: HeaderLook) {
    val (_, collapsed) = headerEnds(to)

    stage.open(from)
    collapse()
    stage.recreate(to)

    assertHeader(collapsed, "collapsed header")
    compose.onNodeWithText(manyRows.rows.first().name).assertDoesNotExist()
  }

  /** The lower edges of an expanded and of a collapsed header on fresh screens. */
  private fun headerEnds(look: HeaderLook): Pair<Float, Float> {
    stage.open(look)
    val expanded = headerEnd()
    collapse()
    val collapsed = headerEnd()
    assertTrue(collapsed < expanded, "setup: $collapsed px collapsed, $expanded px expanded")
    return expanded to collapsed
  }

  private fun assertHeader(expected: Float, message: String) {
    compose.waitForIdle()
    val actual = headerEnd()
    assertTrue(abs(actual - expected) <= TOLERANCE_PX, "$message: $actual px, not $expected px")
  }

  private fun collapse() {
    repeat(SWIPES) {
      compose.onNodeWithTag(EXERCISES_LIST_TAG).performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
  }

  /** Collapses the header by itself: the list stays at its top. */
  private fun dragHeaderUp() {
    val start = headerEnd() * 3 / 4
    compose.onRoot().performTouchInput { swipe(Offset(centerX, start), Offset(centerX, 1f)) }
    compose.waitForIdle()
  }

  /** The search field is the first view below the header and never scrolls. */
  private fun headerEnd(): Float =
    compose
      .onNodeWithContentDescription(stage.context.getString(R.string.catalog_search_label))
      .fetchSemanticsNode()
      .positionInRoot
      .y
}
