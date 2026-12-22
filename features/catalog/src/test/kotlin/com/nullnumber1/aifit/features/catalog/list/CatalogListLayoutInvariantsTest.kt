package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.LONG_RU_SUGGESTION
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Catalog rows and coach suggestions keep their text clear of clipping and mid-word breaks over the
 * full font, locale and width matrix. The screenshot fixture is varied with the longest localized
 * exercise name in the catalog, used in both a row and a proposal.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogListLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  @Test
  fun rowsKeepLayoutInvariantsAtTheTop() {
    render()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = exerciseNames())
  }

  @Test
  fun rowsKeepLayoutInvariantsAtTheEndOfTheScroll() {
    render()
    val scroll = compose.onNodeWithTag(EXERCISES_LIST_TAG)
    scroll.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, FAR_PX)) }
    compose.waitForIdle()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = exerciseNames())
  }

  @Test
  fun suggestionKeepsLayoutInvariants() {
    render()
    compose.assertLayoutInvariants(
      compose.onNodeWithTag(SUGGESTIONS_TAG),
      exerciseNames = exerciseNames(),
    )
  }

  private fun render() {
    compose.setContent {
      matrix.Content {
        AppTheme { Surface { CatalogContent(longContent(), {}, {}, {}, {}, {}, {}, {}) } }
      }
    }
    compose.waitForIdle()
  }

  companion object {
    private const val FAR_PX = 1_000_000f
    private const val LONG_EN_CAPTION =
      "Kneeling hip flexor stretch with a long English description"
    private const val SUGGESTION_DESCRIPTION =
      "Slow and controlled, without sudden moves or a pause at the end point."

    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{index}: {0}")
    fun configurations(): List<Array<Any>> = LayoutMatrix.cases()

    private fun exerciseNames(): Set<String> =
      longContent().let { content ->
        (content.rows.map { it.name } + content.suggestions.map { it.name }).toSet()
      }

    /** The screenshot fixture varied with the longest localized name in a row and a proposal. */
    private fun longContent(): CatalogUiState.Content {
      val sample = sampleCatalogContent()
      return sample.copy(
        rows =
          sample.rows.mapIndexed { index, row ->
            if (index == 0) row.copy(name = LONG_RU_SUGGESTION, nameEnglish = LONG_EN_CAPTION)
            else row
          },
        suggestions =
          listOf(
            SuggestionUi(
              "workout-1",
              1,
              0,
              LONG_RU_SUGGESTION,
              MovementPattern.Mobility,
              listOf(Equipment.Bodyweight),
              SUGGESTION_DESCRIPTION,
            ),
          ),
      )
    }
  }
}
