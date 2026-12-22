package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.features.checkin.CheckinScreen
import com.nullnumber1.aifit.features.checkin.CheckinTags
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.R
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ENGLISH = "en-w411dp-h700dp-xxhdpi"
private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val LOW_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private const val TALL_WINDOW = "en-w411dp-h2400dp-xxhdpi"

/** Acceptance tests of #640 on Check-in. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = ENGLISH)
class CheckinTopEdgeAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val stage =
    ScrollEdgeStage(compose, CheckinTags.SCROLL) {
      CheckinScreen(
        state =
          CheckinUiState(
            minutes = CheckinUiState.LONG_MINUTES,
            energy = 4,
            soreAreas = BodyArea.entries.toSet(),
            note = "Synthetic note",
            places = listOf(Place("park", "Park", PlaceType.OutdoorPark)),
            selectedPlaceId = "park",
          ),
        onMinutes = {},
        onEnergy = {},
        onToggleArea = {},
        onNote = {},
        onGenerate = {},
      )
    }

  @Test fun `content cut by the top edge fades into the background`() = assertTopFadesInEveryTheme()

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun `content cut by the top edge fades at font scale two`() = assertTopFadesInEveryTheme()

  @Test
  @Config(qualifiers = LOW_WINDOW)
  fun `content cut by the top edge fades in a low window beside a cutout`() =
    assertTopFadesInEveryTheme(sideCutout = true)

  @Test
  fun `the top fade goes when the content is back at its start`() {
    stage.open()
    stage.cutWithTopEdge(::cutContent)
    stage.assertTopFades("scrolled")

    stage.scrollToStart()

    stage.assertNoFade(FadeEdge.Top)
  }

  @Test
  fun `the top edge has no fade before scrolling`() {
    stage.open()

    stage.assertHasContentBelow()
    stage.assertNoFade(FadeEdge.Top)
  }

  @Test
  @Config(qualifiers = TALL_WINDOW)
  fun `content that fits has no fade at either edge`() {
    stage.open()

    stage.assertNothingToScroll()
    stage.assertNoFade(FadeEdge.Top)
    stage.assertNoFade(FadeEdge.Bottom)
  }

  @Test fun `the bottom edge behaves as before`() = assertBottomAsBefore()

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun `the bottom edge behaves as before at font scale two`() = assertBottomAsBefore()

  private fun assertTopFadesInEveryTheme(sideCutout: Boolean = false) {
    stage.open(sideCutout)
    stage.cutWithTopEdge(::cutContent)

    EdgeThemes.forEach { (name, settings) ->
      stage.show(settings)
      stage.assertTopFades(name)
    }
  }

  private fun assertBottomAsBefore() {
    stage.open()
    stage.scrollToMiddle()
    EdgeThemes.forEach { (name, settings) ->
      stage.show(settings)
      stage.assertBottomFades(name)
    }

    stage.scrollToEnd()

    stage.assertNoFade(FadeEdge.Bottom)
  }

  /** The title of the first island: the edge goes through its icon and its container. */
  private fun cutContent(): SemanticsNode {
    val context = ApplicationProvider.getApplicationContext<Context>()
    return compose
      .onNodeWithText(context.getString(R.string.checkin_place_label), useUnmergedTree = true)
      .fetchSemanticsNode()
  }
}
