package com.nullnumber1.aifit.features.onboarding.acceptance

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.component.island.IslandRowAnchorKey
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.EquipmentPickerSheet
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The first-run picker already keeps chosen items in its results and marks them as added. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h2400dp-xxhdpi")
class OnboardingEquipmentPickerAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)

  @Test
  fun `an added item stays in the results with the added badge`() {
    val place =
      PlaceDraft(
        id = "home",
        name = "Home",
        type = PlaceType.Home,
        weatherMatters = false,
        inventory = mapOf(treadmill to EquipmentStatus.Available),
      )
    var query by mutableStateOf("")
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          EquipmentPickerSheet(
            place = place,
            pool =
              listOf(
                EquipmentItemUi(treadmill),
                EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Barbell)),
              ),
            query = query,
            onQuery = { query = it },
            onEvent = {},
            onAddCustom = { _, _ -> },
            onDismiss = {},
          )
        }
      }
    }
    compose.waitForIdle()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput("treadm")
    compose.waitForIdle()

    val row =
      compose
        .onNodeWithTag(PlaceEditorTags.pickerItem(treadmill), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue("The added item has no badge", row.allNodes().any { it.hasText(addedLabel()) })
    assertTrue(
      "The added item has no leading anchor",
      row.allNodes().any { it.config.getOrNull(IslandRowAnchorKey) != null },
    )
    compose.onNodeWithText(customLabel("treadm")).assertDoesNotExist()
  }

  private fun addedLabel(): String = context.getString(R.string.place_editor_added)

  private fun customLabel(query: String): String =
    context.getString(R.string.place_editor_add_custom, query)
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

private fun SemanticsNode.hasText(value: String): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
