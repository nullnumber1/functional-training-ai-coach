package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The block and the item are parts of the name only when the exercise repeats (#731). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewWeightNameTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `only an exercise of two blocks says its block`() {
    show(REPEATED)

    assertName("s:0:0:0", "Back squat, block 1, set 1, actual weight")
    assertName("s:0:0:1", "Back squat, block 1, set 2, actual weight")
    assertName("s:0:1:0", "Bench press, set 1, actual weight")
    assertName("s:2:0:0", "Back squat, block 3, set 1, actual weight")
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the block is said in Russian`() {
    show(REPEATED)

    assertName("s:2:0:0", "Back squat, блок 3, подход 1, вес по факту")
    assertName("s:0:1:0", "Bench press, подход 1, вес по факту")
  }

  @Test
  fun `two exercises with the same shown name say their blocks`() {
    // Neither id is in the catalog, so both rows show the same fallback name.
    show(
      listOf(
        row("s:0:0:0", ReviewTitle.Catalog("synthetic_one")),
        row("s:1:0:0", ReviewTitle.Catalog("synthetic_two")),
      ),
    )

    assertName("s:0:0:0", "Exercise, block 1, set 1, actual weight")
    assertName("s:1:0:0", "Exercise, block 2, set 1, actual weight")
  }

  @Test
  fun `an exercise that repeats inside the only block says its item`() {
    show(
      listOf(
        row("s:0:0:0", ReviewTitle.Text("Back squat")),
        row("s:0:1:0", ReviewTitle.Text("Bench press")),
        row("s:0:2:0", ReviewTitle.Text("Back squat")),
      ),
    )

    assertName("s:0:0:0", "Back squat, item 1, set 1, actual weight")
    assertName("s:0:1:0", "Bench press, set 1, actual weight")
    assertName("s:0:2:0", "Back squat, item 3, set 1, actual weight")
  }

  @Test
  fun `the item is said only in the block where the exercise repeats`() {
    show(REPEATED_IN_SECOND_BLOCK)

    assertName("s:0:0:0", "Back squat, block 1, set 1, actual weight")
    assertName("s:1:0:0", "Back squat, block 2, item 1, set 1, actual weight")
    assertName("s:1:2:0", "Back squat, block 2, item 3, set 1, actual weight")
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the item is said in Russian`() {
    show(REPEATED_IN_SECOND_BLOCK)

    assertName("s:1:2:0", "Back squat, блок 2, пункт 3, подход 1, вес по факту")
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the item of the only block is said in Russian`() {
    show(REPEATED_IN_SECOND_BLOCK.drop(1))

    assertName("s:1:2:0", "Back squat, пункт 3, подход 1, вес по факту")
  }

  private fun assertName(key: String, expected: String) {
    val names =
      compose
        .onAllNodes(
          SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription) and
            hasAnyAncestor(hasTestTag("summary-review-kg-$key")),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .flatMap { it.config[SemanticsProperties.ContentDescription] }
    assertEquals(listOf(expected), names, "name of the weight field $key")
  }

  private fun show(rows: List<ReviewRow>) {
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = DebriefUiState.Review(rows),
            callbacks = DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {}),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    val REPEATED =
      listOf(
        row("s:0:0:0", ReviewTitle.Text("Back squat")),
        row("s:0:0:1", ReviewTitle.Text("Back squat")),
        row("s:0:1:0", ReviewTitle.Text("Bench press")),
        row("s:2:0:0", ReviewTitle.Text("Back squat")),
      )

    val REPEATED_IN_SECOND_BLOCK =
      listOf(
        row("s:0:0:0", ReviewTitle.Text("Back squat")),
        row("s:1:0:0", ReviewTitle.Text("Back squat")),
        row("s:1:2:0", ReviewTitle.Text("Back squat")),
      )

    fun row(key: String, title: ReviewTitle) =
      ReviewRow(
        key = key,
        title = title,
        plan = ReviewValues(kg = 80.0, reps = 8),
        actual = ReviewValues(kg = 82.5, reps = 8),
        editableKg = true,
      )
  }
}
