package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.test.assertEquals
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A long catalog must compose a window of rows, not every row, while every row stays reachable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogLazyListTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `only a window of rows is composed and the last row is reachable by scrolling`() {
    val rows =
      (0 until 700).map { index ->
        ExerciseRowUi(
          id = "row_$index",
          name = "Exercise $index",
          pattern = MovementPattern.Squat,
          equipment = emptyList(),
          custom = false,
          available = true,
        )
      }
    compose.setContent {
      AppTheme {
        CatalogContent(
          CatalogUiState.Content(
            filter = CatalogFilter(),
            rows = rows,
            suggestions = emptyList(),
            confirming = emptySet(),
            patternCounts = emptyMap(),
            equipmentCounts = emptyMap(),
          ),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
        )
      }
    }
    compose.waitForIdle()

    // Row names exist in both the eager and the lazy version, so this fails on the old code
    // because all 700 rows were composed, not because a new test seam is missing.
    val initial =
      compose.onAllNodes(hasText("Exercise ", substring = true)).fetchSemanticsNodes().size
    check(initial < 100) { "composed all $initial rows on the first frame" }

    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Exercise 699"))
    compose.onNodeWithText("Exercise 699").assertIsDisplayed()
  }

  @Test
  fun `section gap after suggestions is the same for empty and populated results`() {
    val initial = sampleCatalogContent()
    var state by mutableStateOf(initial)
    compose.setContent {
      AppTheme {
        CatalogContent(state, {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
    val populatedGap = gapAfterSuggestions()

    state = initial.copy(rows = emptyList())
    compose.waitForIdle()
    val emptyGap = gapAfterSuggestions()

    val expected = with(compose.density) { AppTheme.spacing.xl.toPx() }
    assertEquals(expected, populatedGap, 1f)
    assertEquals(populatedGap, emptyGap, 1f, "gap changed when the filter became empty")
  }

  private fun gapAfterSuggestions(): Float {
    val suggestions = compose.onNodeWithTag(SUGGESTIONS_TAG).fetchSemanticsNode()
    val header = compose.onNodeWithTag(EXERCISES_HEADER_TAG).fetchSemanticsNode()
    return header.boundsInRoot.top - suggestions.boundsInRoot.bottom
  }
}
