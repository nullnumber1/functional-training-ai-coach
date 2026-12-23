package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.sampleCatalogContent
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val SEARCH_NAME = "Search exercises"

/** The name of the search is next to the typed text, not in place of it, and is said once. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogSearchNameTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `an empty search says its name once`() = assertNameSaidOnce(query = "")

  @Test fun `a filled search says its name once`() = assertNameSaidOnce(query = "squat")

  private fun assertNameSaidOnce(query: String) {
    val state = sampleCatalogContent().copy(filter = CatalogFilter(query = query))
    compose.setContent {
      AppTheme { Surface { CatalogContent(state, {}, {}, {}, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()

    compose
      .onNode(hasSetTextAction(), useUnmergedTree = true)
      .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    val said =
      compose
        .onAllNodes(
          (hasContentDescription(SEARCH_NAME) or hasText(SEARCH_NAME)) and
            SemanticsMatcher.keyNotDefined(SemanticsProperties.HideFromAccessibility),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
    assertEquals(1, said.size, "nodes that say the name with '$query'")
  }
}
