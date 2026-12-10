package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.motion.LocalSharedTransitionScope
import com.nullnumber1.aifit.core.ui.motion.ScreenNavDisplay
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.list.CatalogContent
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import com.nullnumber1.aifit.navigation.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * During a predictive back gesture the exercise title stays part of the shrinking card: it is
 * scaled and moved with the card instead of flying over it to the catalog row.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogPredictiveBackTitleTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val input = DirectNavigationEventInput()

  private val catalog =
    sampleCatalogContent()
      .copy(rows = listOf(sampleCatalogContent().rows.first()), suggestions = emptyList())
  private val detail =
    sampleDetailContent.copy(
      exercise =
        sampleDetailContent.exercise.copy(
          id = catalog.rows.single().id,
          name = catalog.rows.single().name,
        ),
    )
  private val title = catalog.rows.single().name

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `the title stays inside the card at half gesture progress`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    setNavContent()
    compose.onNodeWithText(title).performClick()
    compose.waitForIdle()
    val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val header = cardTitle()
    assertEquals(screen, cardBounds())

    compose.mainClock.autoAdvance = false
    val edge = NavigationEvent.EDGE_LEFT
    compose.runOnIdle { input.backStarted(NavigationEvent(swipeEdge = edge, progress = 0f)) }
    // A finger drags in small steps; the capture draws the frame so layer transforms reach
    // semantics.
    for (step in 1..GESTURE_STEPS) {
      val progress = HALF * step / GESTURE_STEPS
      compose.runOnIdle {
        input.backProgressed(NavigationEvent(swipeEdge = edge, progress = progress))
      }
      repeat(FRAMES_PER_STEP) { compose.mainClock.advanceTimeByFrame() }
    }
    compose.onRoot().captureToImage()

    val card = cardBounds()
    val scale = card.width / screen.width
    assertTrue("card scale $scale must be between 0.9 and 1", scale > 0.9f && scale < 0.99f)
    val during = cardTitle()
    assertTrue("title $during left the card $card", card.contains(during.topLeft))
    assertTrue("title $during left the card $card", card.contains(during.bottomRight))
    // Where the header title lands if it is drawn as part of the scaled card.
    val expected =
      Rect(
        left = card.left + (header.left - screen.left) * scale,
        top = card.top + (header.top - screen.top) * scale,
        right = card.left + (header.right - screen.left) * scale,
        bottom = card.top + (header.bottom - screen.top) * scale,
      )
    assertRectEquals(expected, during)
  }

  private fun assertRectEquals(expected: Rect, actual: Rect) {
    val message = "title $actual is not part of the card, expected $expected"
    assertEquals(message, expected.left, actual.left, TOLERANCE_PX)
    assertEquals(message, expected.top, actual.top, TOLERANCE_PX)
    assertEquals(message, expected.right, actual.right, TOLERANCE_PX)
    assertEquals(message, expected.bottom, actual.bottom, TOLERANCE_PX)
  }

  private fun cardTitle(): Rect =
    compose
      .onNode(hasText(title) and hasAnyAncestor(hasTestTag(CARD)))
      .fetchSemanticsNode()
      .boundsInRoot

  private fun cardBounds(): Rect = compose.onNodeWithTag(CARD).fetchSemanticsNode().boundsInRoot

  private fun setNavContent() {
    compose.setContent {
      AppTheme {
        val owner = checkNotNull(LocalNavigationEventDispatcherOwner.current)
        DisposableEffect(owner) {
          owner.navigationEventDispatcher.addInput(input)
          onDispose { owner.navigationEventDispatcher.removeInput(input) }
        }
        SharedTransitionLayout {
          CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            val backStack = rememberNavBackStack(Destination.Catalog)
            ScreenNavDisplay(
              backStack = backStack,
              onBack = { backStack.removeLastOrNull() },
              entryProvider =
                entryProvider<NavKey> {
                  entry<Destination.Catalog> {
                    CatalogContent(
                      state = catalog,
                      onQuery = {},
                      onTogglePattern = {},
                      onToggleEquipment = {},
                      onClearFilters = {},
                      onOpen = { backStack.add(Destination.ExerciseDetail(it)) },
                      onConfirm = {},
                      onRetry = {},
                    )
                  }
                  entry<Destination.ExerciseDetail> {
                    Box(Modifier.testTag(CARD)) {
                      ExerciseDetailScreen(detail, { backStack.removeLastOrNull() }, {})
                    }
                  }
                },
            )
          }
        }
      }
    }
  }

  private companion object {
    const val CARD = "card"
    const val HALF = 0.5f
    const val GESTURE_STEPS = 5
    const val FRAMES_PER_STEP = 3
    const val TOLERANCE_PX = 2f
  }
}
