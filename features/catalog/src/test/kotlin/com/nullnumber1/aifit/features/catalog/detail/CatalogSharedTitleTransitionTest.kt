package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.motion.LocalSharedTransitionScope
import com.nullnumber1.aifit.core.ui.motion.SharedTitleSemantics
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.R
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

/** One shared-element pair: the catalog row title and the exercise card header title. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogSharedTitleTransitionTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  private val catalog =
    sampleCatalogContent()
      .copy(
        rows = listOf(sampleCatalogContent().rows.first()),
        suggestions = emptyList(),
      )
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
  fun `the title animates between the catalog row and the card header`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setNavContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    val row = compose.onNodeWithText(title).fetchSemanticsNode()
    assertEquals(true, row.config[SharedTitleSemantics.Active])
    val rowTop = row.boundsInRoot.top

    compose.onNodeWithText(title).performClick()
    settle()

    // A duplicate shared key keeps producing frames forever; the nav must reach a quiet state.
    compose.onAllNodes(sharedTitle()).assertCountEquals(1)
    compose.onAllNodesWithText(title).assertCountEquals(1)
    compose.onNodeWithText(title).assertIsDisplayed()
    val header = compose.onNodeWithText(title).fetchSemanticsNode()
    assertEquals(true, header.config[SharedTitleSemantics.Active])
    assertTrue("expected the title above the row", header.boundsInRoot.top < rowTop)
  }

  @Test
  fun `back returns to the catalog row and settles`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    setNavContent()
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
    compose.onNodeWithText(title).performClick()
    settle()

    val backLabel =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.catalog_detail_back)
    compose.onNodeWithContentDescription(backLabel).performClick()
    settle()

    compose.onAllNodesWithText(title).assertCountEquals(1)
    compose.onNodeWithText(title).assertIsDisplayed()
    assertEquals(
      true,
      compose.onNodeWithText(title).fetchSemanticsNode().config[SharedTitleSemantics.Active],
    )
  }

  @Test
  fun `the catalog row renders without the shared transition wrapper`() {
    compose.setContent { AppTheme { CatalogContent(catalog, {}, {}, {}, {}, {}, {}, {}) } }

    compose.onNodeWithText(title).assertExists()
    assertEquals(
      null,
      compose
        .onNodeWithText(title)
        .fetchSemanticsNode()
        .config
        .getOrNull(SharedTitleSemantics.Active),
    )
  }

  @Test
  fun `the exercise card renders without the shared transition wrapper`() {
    compose.setContent { AppTheme { ExerciseDetailScreen(detail, {}, {}) } }

    compose.onNodeWithText(title).assertExists()
    assertEquals(
      null,
      compose
        .onNodeWithText(title)
        .fetchSemanticsNode()
        .config
        .getOrNull(SharedTitleSemantics.Active),
    )
  }

  private fun setNavContent() {
    compose.setContent {
      AppTheme {
        SharedTransitionLayout {
          CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            val backStack = rememberNavBackStack(Destination.Catalog)
            NavDisplay(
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
                    ExerciseDetailScreen(detail, { backStack.removeLastOrNull() }, {})
                  }
                },
            )
          }
        }
      }
    }
  }

  /** Let the shared transition finish, then require the nav to be idle without any bypass. */
  private fun settle() {
    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.mainClock.autoAdvance = true
    compose.waitForIdle()
  }

  private fun sharedTitle() =
    hasText(title) and SemanticsMatcher.expectValue(SharedTitleSemantics.Active, true)

  private companion object {
    const val SETTLE_MS = 5000L
  }
}
