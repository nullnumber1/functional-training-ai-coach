package com.nullnumber1.aifit.core.ui.place

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The place editor has one filled primary action, Save, with an icon. Adding equipment is a
 * secondary row of the inventory island, and a disabled Delete carries its reason directly under
 * the button, centered with it, both visually and in its state for TalkBack.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h2400dp-xxhdpi", fontScale = 2f)
class PlaceEditorActionsTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `save is the single filled primary action`() {
    render(canDelete = false)
    val saveLabel = label(R.string.place_editor_save)

    compose.onNodeWithTag(PlaceEditorTags.SAVE).assertIsEnabled().assert(hasText(saveLabel))
    compose
      .onNodeWithTag(PlaceEditorTags.SAVE, useUnmergedTree = true)
      .assert(hasAnyDescendant(hasTestTag(PlaceEditorTags.SAVE_ICON)))

    // The add-equipment control is a secondary island row, not a button competing with Save.
    compose
      .onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT)
      .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Role))

    // Exactly one enabled labelled button remains: the outlined Delete is disabled and the
    // add-equipment control is a row, so Save is the only actionable primary control. Icon-only
    // buttons (the overflow indicator of the place type group at a large font scale) are not
    // primary actions and carry no text.
    val enabledButtons = compose.onAllNodes(enabledLabelledButton).fetchSemanticsNodes()
    assertEquals(
      "enabled labelled buttons: ${enabledButtons.map { it.config }}",
      1,
      enabledButtons.size,
    )
    assertTrue(
      "the single enabled button is not Save: ${enabledButtons.single().config}",
      enabledButtons.single().config.getOrNull(SemanticsProperties.Text)?.any {
        it.text == saveLabel
      } == true,
    )
  }

  @Test
  fun `disabled delete shows its reason attached to the control`() {
    render(canDelete = false)
    val reason = label(R.string.place_editor_delete_last)

    compose
      .onNodeWithTag(PlaceEditorTags.DELETE)
      .assertIsNotEnabled()
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reason))

    val delete = compose.onNodeWithTag(PlaceEditorTags.DELETE).fetchSemanticsNode().boundsInRoot
    val reasonBounds =
      compose
        .onNodeWithTag(PlaceEditorTags.DELETE_REASON, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val xs = with(compose.density) { AppTheme.spacing.xs.toPx() }
    assertTrue(
      "reason is ${reasonBounds.top - delete.bottom}px below delete, expected $xs",
      abs(reasonBounds.top - delete.bottom - xs) <= 1f,
    )
    assertTrue(
      "reason is not centered under delete: ${reasonBounds.center.x} vs ${delete.center.x}",
      abs(reasonBounds.center.x - delete.center.x) <= 1f,
    )
  }

  @Test
  fun `save is the last action and keeps the primary action height`() {
    render(canDelete = false)
    val save = compose.onNodeWithTag(PlaceEditorTags.SAVE).fetchSemanticsNode().boundsInRoot
    val reason =
      compose
        .onNodeWithTag(PlaceEditorTags.DELETE_REASON, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val primaryAction = with(compose.density) { AppTheme.sizes.primaryAction.toPx() }
    assertTrue("save is only ${save.height}px tall", save.height >= primaryAction - 1f)
    assertTrue("save is not below the delete reason", save.top >= reason.bottom)
  }

  @Test
  fun `an enabled delete has no reason text`() {
    render(canDelete = true)
    compose.onNodeWithTag(PlaceEditorTags.DELETE).assertIsEnabled()
    val reasons =
      compose
        .onAllNodes(hasTestTag(PlaceEditorTags.DELETE_REASON), useUnmergedTree = true)
        .fetchSemanticsNodes()
    assertEquals(0, reasons.size)
  }

  private fun render(canDelete: Boolean) {
    compose.setContent {
      AppTheme {
        Surface {
          Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m)) {
            PlaceEditorBody(
              draft =
                PlaceDraft(
                  id = "gym",
                  name = "Gym",
                  type = PlaceType.Gym,
                  weatherMatters = false,
                ),
              pool = emptyList(),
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
              canDelete = canDelete,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun label(id: Int): String = context.getString(id)

  private val enabledLabelledButton =
    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
      isEnabled() and
      SemanticsMatcher("has text") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.isNotBlank() }
      }
}
