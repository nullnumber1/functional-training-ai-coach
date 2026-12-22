package com.nullnumber1.aifit.core.ui.acceptance

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.island.IslandContentInset
import com.nullnumber1.aifit.core.ui.component.island.IslandRowAnchorKey
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.EquipmentPickerBody
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The shared picker body shows an already added result with its badge instead of offering a
 * duplicate custom item, keeps the custom row for a query without a match, and anchors both kinds
 * of row with a shaped leading icon.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h2400dp-xxhdpi")
class EquipmentPickerBodyAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)

  @Test
  fun `a selected result keeps its row and shows the added badge`() {
    render("treadm", listOf(EquipmentItemUi(treadmill)), setOf(treadmill))

    val row =
      compose
        .onNodeWithTag(PlaceEditorTags.pickerItem(treadmill), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue("The added result has no badge", row.allNodes().any { it.hasText(addedLabel()) })
    compose.onNodeWithText(customLabel("treadm")).assertDoesNotExist()
  }

  @Test
  fun `a query without a match offers the custom item`() {
    render("zzz", emptyList(), emptySet())

    compose.onNodeWithText(customLabel("zzz")).assertExists()
  }

  @Test
  fun `a result row carries a leading anchor`() {
    render("treadm", listOf(EquipmentItemUi(treadmill)), setOf(treadmill))

    val row =
      compose
        .onNodeWithTag(PlaceEditorTags.pickerItem(treadmill), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue("The result row has no leading anchor", row.hasAnchor())
  }

  @Test
  fun `the custom row carries a leading anchor`() {
    render("zzz", emptyList(), emptySet())

    val row =
      compose
        .onNodeWithText(customLabel("zzz"), useUnmergedTree = true)
        .fetchSemanticsNode()
        .ancestorIslandRow()
    assertNotNull("The custom text is not inside an island row", row)
    assertTrue("The custom row has no leading anchor", row!!.hasAnchor())
  }

  private fun render(
    query: String,
    results: List<EquipmentItemUi>,
    selected: Set<EquipmentRef>,
  ) {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          Column {
            EquipmentPickerBody(
              query = query,
              suggestions = emptyList(),
              results = results,
              selected = selected,
              onQuery = {},
              onPick = {},
              onAddCustom = {},
              onDone = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun addedLabel(): String = context.getString(R.string.place_editor_added)

  private fun customLabel(query: String): String =
    context.getString(R.string.place_editor_add_custom, query)
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

private fun SemanticsNode.hasText(value: String): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true

private fun SemanticsNode.hasAnchor(): Boolean =
  allNodes().any { it.config.getOrNull(IslandRowAnchorKey) != null }

private fun SemanticsNode.ancestorIslandRow(): SemanticsNode? =
  generateSequence(this) { it.parent }
    .firstOrNull {
      it.config.getOrNull(IslandContentInset) != null
    }
