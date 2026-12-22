package com.nullnumber1.aifit.core.ui.place

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A place saved from any order must show its inventory in the same order as the new-place sheet:
 * catalog order for built-ins, then custom creation order. Labels are localized, so the rendered
 * order is checked by test tag in both locales.
 */
abstract class PlaceInventoryOrderTestBase {
  @get:Rule val compose = createComposeRule()

  private val barbell = EquipmentRef.BuiltIn(Equipment.Barbell)
  private val rower = EquipmentRef.BuiltIn(Equipment.Rower)
  private val band = EquipmentRef.BuiltIn(Equipment.Band)
  private val sled = EquipmentRef.Custom("a_sled")
  private val roller = EquipmentRef.Custom("b_roller")
  private val pool = (listOf(barbell, rower, band) + listOf(sled, roller)).map(::EquipmentItemUi)

  @Test
  fun `saved inventory order equals the new place order`() {
    // The new-place sheet lists catalog items first, then customs in creation order.
    val newPlaceOrder = listOf(barbell, rower, band, sled, roller)
    // A reloaded place reaches the sheet in storage order, not in catalog order.
    val savedDraft = newPlaceOrder.reversed().associateWith { EquipmentStatus.Available }

    assertEquals(newPlaceOrder.map(PlaceEditorTags::inventoryItem), renderedInventory(savedDraft))
  }

  private fun renderedInventory(inventory: Map<EquipmentRef, EquipmentStatus>): List<String> {
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            PlaceEditorBody(
              draft =
                PlaceDraft(
                  id = "gym",
                  name = "Gym",
                  type = PlaceType.Gym,
                  weatherMatters = false,
                  inventory = inventory,
                ),
              pool = pool,
              onName = {},
              onNameDone = {},
              onType = {},
              onWeather = {},
              onAddEquipment = {},
              onRemoveItem = {},
              onItemStatus = { _, _ -> },
              onInventoryNote = {},
              onInventoryNoteDone = {},
              onDelete = {},
              onSave = {},
            )
          }
        }
      }
    }
    val inventoryItem =
      SemanticsMatcher("place inventory item") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("place-sheet-item:") == true
      }
    return compose
      .onAllNodes(inventoryItem, useUnmergedTree = true)
      .fetchSemanticsNodes()
      .sortedBy { it.boundsInRoot.top }
      .map { it.config[SemanticsProperties.TestTag] }
  }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceInventoryOrderEnTest : PlaceInventoryOrderTestBase()

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class PlaceInventoryOrderRuTest : PlaceInventoryOrderTestBase()
