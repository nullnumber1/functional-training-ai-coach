package com.nullnumber1.aifit.features.checkin.acceptance

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.today.RUN_PLACE_CONFIRM_TAG
import com.nullnumber1.aifit.features.checkin.today.RunPlaceSheetContent
import com.nullnumber1.aifit.features.checkin.today.RunPlacesUi
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A difference this large is a drawing, not the dither of a background. */
private const val DRAWN_DELTA = 8

private val isChoice = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

/** Acceptance tests of #696, part 1: the place sheet of "Start a run". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlaceSheetAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `the only place is a row with an icon and not a choice`() {
    showContent(syntheticPark)

    assertRow(syntheticPark)
    assertAnchor(syntheticPark)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the only place is a row with an icon in Russian`() {
    showContent(syntheticPark)

    assertRow(syntheticPark)
    assertAnchor(syntheticPark)
  }

  @Test
  fun `Start has an icon with one place`() {
    showContent(syntheticPark)

    assertStartIcon()
  }

  @Test
  fun `Start has an icon with two places`() {
    showContent(syntheticPark, syntheticTrack)

    assertStartIcon()
  }

  @Test
  fun `Start uses the only place`() {
    val today = TodayStage(compose)
    today.show()

    today.openRunSheet()
    assertRow(syntheticPark)
    today.confirm().assertIsEnabled().performClick()
    compose.waitForIdle()

    assertEquals(listOf(syntheticPark.id), today.runPlaces)
    assertEquals(1, today.openedRuns.size)
  }

  @Test
  fun `two places are still a choice and Start uses the chosen one`() {
    val today = TodayStage(compose, places = listOf(syntheticPark, syntheticTrack))
    today.show()

    today.openRunSheet()
    compose.onNodeWithText(syntheticPark.name).assertIsSelected()
    compose.onNodeWithText(syntheticTrack.name).assertIsNotSelected().performClick()
    compose.waitForIdle()
    compose.onNodeWithText(syntheticTrack.name).assertIsSelected()
    compose.onNodeWithText(syntheticPark.name).assertIsNotSelected()
    today.confirm().assertIsEnabled().performClick()
    compose.waitForIdle()

    assertEquals(listOf(syntheticTrack.id), today.runPlaces)
  }

  @Test
  fun `the sheet opened again after Back shows the same place and no run is started`() {
    val today = TodayStage(compose)
    today.show()
    today.openRunSheet()
    assertRow(syntheticPark)

    today.pressBackInSheet()
    assertEquals(emptyList(), today.runPlaces)
    today.openRunSheet()

    assertRow(syntheticPark)
    today.confirm().assertIsEnabled()
    assertEquals(emptyList(), today.runPlaces)
  }

  @Test
  fun `process death with the sheet open leads to Today without a run`() {
    val today = TodayStage(compose)
    today.show()
    today.openRunSheet()

    today.killProcess()

    compose.onNodeWithText(today.text(R.string.today_no_workout_title)).assertIsDisplayed()
    assertEquals(emptyList(), today.runPlaces)
    assertEquals(emptyList(), today.openedRuns)
  }

  @Test
  fun `two taps on Start create one run`() {
    val today = TodayStage(compose)
    today.show()
    today.openRunSheet()
    val node = today.confirm().fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)

    compose.runOnUiThread { listOf(tap(), tap()) }
    compose.waitForIdle()

    assertEquals(listOf(syntheticPark.id), today.runPlaces)
    assertEquals(1, today.openedRuns.size)
  }

  @Test
  fun `after one of two places is deleted the other one is a row and Start uses it`() {
    val today = TodayStage(compose, places = listOf(syntheticPark, syntheticTrack))
    today.show()
    today.openRunSheet()
    compose.onNodeWithText(syntheticPark.name).assertIsSelected()
    today.pressBackInSheet()

    today.offer(listOf(syntheticTrack))
    today.openRunSheet()

    compose.onAllNodesWithText(syntheticPark.name).assertCountEquals(0)
    assertRow(syntheticTrack)
    today.confirm().assertIsEnabled().performClick()
    compose.waitForIdle()
    assertEquals(listOf(syntheticTrack.id), today.runPlaces)
  }

  private fun showContent(vararg places: Place) {
    val state = RunPlacesUi(places = places.toList(), selectedId = places.first().id)
    compose.setContent {
      AppTheme {
        Surface {
          RunPlaceSheetContent(state, onSelect = {}, onConfirm = {}, onDismiss = {})
        }
      }
    }
    compose.waitForIdle()
    compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG).assertIsEnabled()
  }

  /** The place is shown, and there is nothing to tap or to select. */
  private fun assertRow(place: Place) {
    val row = compose.onNodeWithText(place.name).assertIsDisplayed().fetchSemanticsNode()
    assertFalse(SemanticsActions.OnClick in row.config, "\"${place.name}\" can be tapped")
    compose.onAllNodes(isChoice).assertCountEquals(0)
  }

  /** The name stands at the start of its row, behind an icon. */
  private fun assertAnchor(place: Place) {
    val name =
      compose.onNodeWithText(place.name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    assertTrue(name.left <= px(96), "\"${place.name}\" starts at ${name.left} px, not in a row")
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val left = name.left.roundToInt()
    val middle = name.center.y.roundToInt()
    // The sheet has a side padding of 16 dp, so the row starts there.
    val columns = px(18)..(left - px(2))
    val rows = (middle - px(8))..(middle + px(8))
    val drawn = bitmap.drawnWidth(columns, rows, background = bitmap[left - px(2), middle])
    assertTrue(drawn >= px(10), "only $drawn px are drawn before \"${place.name}\"")
  }

  /** A decorative icon has no semantics: next to one the label is right of the middle. */
  private fun assertStartIcon() {
    val button = compose.onNodeWithTag(RUN_PLACE_CONFIRM_TAG).fetchSemanticsNode().boundsInRoot
    val label =
      compose
        .onNode(
          hasText("Start a run") and hasAnyAncestor(hasTestTag(RUN_PLACE_CONFIRM_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val shift = label.center.x - button.center.x
    assertTrue(shift >= px(8), "the label is $shift px from the middle: no icon before it")
  }

  private fun px(dp: Int): Int = with(compose.density) { dp.dp.roundToPx() }

  private fun Bitmap.drawnWidth(columns: IntRange, rows: IntRange, background: Int): Int {
    val drawn = columns.filter { x ->
      rows.any { y -> delta(this[x, y], background) > DRAWN_DELTA }
    }
    return if (drawn.isEmpty()) 0 else drawn.last() - drawn.first() + 1
  }

  private fun delta(first: Int, second: Int): Int =
    listOf(16, 8, 0).maxOf { shift ->
      abs((first shr shift and 0xFF) - (second shr shift and 0xFF))
    }
}
