package com.nullnumber1.aifit.core.ui.motion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val LIST_TAG = "list"
private const val SWIPES = 3
private const val TOLERANCE_PX = 1f
private const val MANY_ROWS = 40

/** Fits the tall window with either header, but not the low one. */
private const val FEW_ROWS = 6

/** Fits the tall window only below a collapsed header. */
private const val BORDERLINE_ROWS = 10

private val tallWindow = 600.dp
private val lowWindow = 250.dp
private val rowHeight = 48.dp

/** When a list that no longer scrolls expands the header above it (#667). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ShortListHeaderTest {
  @get:Rule val compose = createComposeRule()

  private var rows by mutableIntStateOf(MANY_ROWS)
  private var window by mutableStateOf(tallWindow)

  @Test
  fun `results found behind the keyboard expand the header when the keyboard closes`() {
    val (expanded, collapsed) = collapseOverManyRows()
    compose.runOnIdle { window = lowWindow }
    compose.runOnIdle { rows = FEW_ROWS }
    assertHeader(collapsed, "setup: the results do not fit above the keyboard")

    compose.runOnIdle { window = tallWindow }

    assertHeader(expanded, "expanded header")
  }

  @Test
  fun `results scrolled behind the keyboard expand the header when the keyboard closes`() {
    val (expanded, collapsed) = collapseOverManyRows()
    compose.runOnIdle { window = lowWindow }
    compose.runOnIdle { rows = FEW_ROWS }
    swipeList()
    assertHeader(collapsed, "setup: the results do not fit above the keyboard")

    compose.runOnIdle { window = tallWindow }

    assertHeader(expanded, "expanded header")
  }

  @Test
  fun `a header collapsed by a gesture over a short list stays collapsed`() {
    val (expanded, collapsed) = collapseOverManyRows()
    compose.runOnIdle { rows = FEW_ROWS }
    assertHeader(expanded, "setup: the short list expands the header")

    swipeList()

    assertHeader(collapsed, "collapsed header")
  }

  @Test
  fun `a list that fits only below a collapsed header does not push it open`() {
    val (expanded, collapsed) = collapseOverManyRows()
    compose.runOnIdle { rows = BORDERLINE_ROWS }
    assertHeader(expanded, "setup: the new rows expand the header")

    swipeList()

    assertHeader(collapsed, "collapsed header")
  }

  /** The upper edges of the list below an expanded and below a collapsed header. */
  private fun collapseOverManyRows(): Pair<Float, Float> {
    compose.setContent { AppTheme { Screen() } }
    compose.waitForIdle()
    val expanded = listTop()
    swipeList()
    val collapsed = listTop()
    assertTrue(collapsed < expanded, "setup: $collapsed px collapsed, $expanded px expanded")
    return expanded to collapsed
  }

  private fun swipeList() {
    repeat(SWIPES) {
      compose.onNodeWithTag(LIST_TAG).performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
  }

  private fun assertHeader(expected: Float, message: String) {
    compose.waitForIdle()
    val actual = listTop()
    assertTrue(abs(actual - expected) <= TOLERANCE_PX, "$message: $actual px, not $expected px")
  }

  private fun listTop(): Float =
    compose.onNodeWithTag(LIST_TAG).fetchSemanticsNode().positionInRoot.y

  @Composable
  private fun Screen() {
    val listState = rememberLazyListState()
    val (scrollBehavior, settle) = rememberTwoRowsTopBar(showsContent = true, listState)
    Column(Modifier.height(window).nestedScroll(scrollBehavior.nestedScrollConnection)) {
      SettledFlexibleTopAppBar(
        title = { Text("Exercises") },
        subtitle = { Text("Synthetic library") },
        settle = settle,
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(),
      )
      LazyColumn(Modifier.fillMaxSize().testTag(LIST_TAG), listState) {
        items(rows) { Spacer(Modifier.fillMaxWidth().height(rowHeight)) }
      }
    }
  }
}
