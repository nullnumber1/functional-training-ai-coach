package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.list.CatalogFilter
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.FILTERS_BADGE_TAG
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The search and the filters after process death, a rotation and a return from a card (#712). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogRouteRestoreTest {

  @get:Rule val compose = createComposeRule()

  private val restoration by lazy { StateRestorationTester(compose) }
  private var viewModel = newViewModel()
  private var cardOpen by mutableStateOf(false)
  private val shown = mutableListOf<CatalogUiState>()

  @Test
  fun `a new ViewModel gets the search text and the filters`() {
    open()
    selectThree()

    killProcess()

    assertEquals(THREE, viewModel.currentFilter)
    assertEquals(listOf("goblet_squat"), rows())
    searchField().assert(hasText("squat"))
    compose.onAllNodesWithTag(FILTERS_BADGE_TAG, useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `the full list is never shown after the restoration`() {
    open()
    selectThree()

    killProcess()

    val lists = shown.filterIsInstance<CatalogUiState.Content>()
    assertTrue(lists.isNotEmpty(), "no list was shown after the restoration")
    assertEquals(setOf(listOf("goblet_squat")), lists.map { ids(it) }.toSet())
  }

  @Test
  fun `cleared filters do not come back`() {
    open()
    selectThree()
    killProcess()
    compose.runOnIdle { viewModel.clearFilters() }

    killProcess()

    assertEquals(CatalogFilter(), viewModel.currentFilter)
    assertEquals(4, rows().size)
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun `typing continues the restored text`() {
    open()
    searchField().performTextInput("gob")
    killProcess()

    searchField().performTextInputSelection(TextRange("gob".length))
    searchField().performTextInput("l")

    searchField().assert(hasText("gobl"))
    assertEquals(CatalogFilter("gobl"), viewModel.currentFilter)
    assertEquals(listOf("goblet_squat"), rows())
  }

  @Test
  fun `a rotation keeps the whole text of the same ViewModel`() {
    val long = "a".repeat(FREE_TEXT_MAX_LENGTH + 1)
    open()
    compose.runOnIdle { viewModel.onQuery(long) }

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(CatalogFilter(long), viewModel.currentFilter)
  }

  @Test
  fun `a return from a card keeps the newest filter`() {
    open()
    selectThree()
    killProcess()
    compose.runOnIdle { viewModel.onQuery("goblet") }

    showCard(true)
    showCard(false)

    assertEquals(THREE.copy(query = "goblet"), viewModel.currentFilter)
    assertEquals(listOf("goblet_squat"), rows())
  }

  @Test
  fun `the filter survives process death under an open card`() {
    open()
    selectThree()
    showCard(true)

    killProcess()
    assertEquals(CatalogFilter(), viewModel.currentFilter)
    showCard(false)

    assertEquals(THREE, viewModel.currentFilter)
    assertEquals(listOf("goblet_squat"), rows())
  }

  private fun open() {
    restoration.setContent { AppTheme { Surface { Screen() } } }
    compose.waitForIdle()
  }

  /** The list with a card above it; as in the app, a covered list leaves the composition. */
  @Composable
  private fun Screen() {
    val holder = rememberSaveableStateHolder()
    if (!cardOpen) {
      holder.SaveableStateProvider("list") {
        // Read here, not inside the effect: only a read of the composition runs it again.
        val state = viewModel.state.collectAsStateWithLifecycle().value
        SideEffect { shown += state }
        CatalogRoute(viewModel, onOpen = {})
      }
    }
  }

  private fun selectThree() {
    compose.runOnIdle {
      viewModel.onQuery("squat")
      viewModel.onTogglePattern(MovementPattern.Squat)
      viewModel.onTogglePattern(MovementPattern.PushVertical)
      viewModel.onToggleEquipment(Equipment.Dumbbell)
    }
    compose.waitForIdle()
  }

  private fun killProcess() {
    compose.runOnIdle {
      // Not snapshot state: only the restored screen gets the new ViewModel.
      viewModel = newViewModel()
      shown.clear()
    }
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
  }

  private fun showCard(open: Boolean) {
    compose.runOnIdle { cardOpen = open }
    compose.waitForIdle()
  }

  private fun searchField() = compose.onNode(hasSetTextAction())

  private fun rows() = compose.runOnIdle { ids(viewModel.state.value as CatalogUiState.Content) }

  private fun ids(content: CatalogUiState.Content) = content.rows.map { it.id }

  private fun newViewModel() =
    CatalogViewModel(FakeCatalog(), FakeEquipment(), FakeWorkouts(), FakeConfirmer())

  private companion object {
    val THREE =
      CatalogFilter(
        "squat",
        setOf(MovementPattern.Squat, MovementPattern.PushVertical),
        setOf(Equipment.Dumbbell),
      )
  }
}
