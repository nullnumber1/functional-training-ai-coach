package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.LocationSection
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.LocationSearchUi
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The retry action is a left-aligned continuation of the error copy, not an indented control. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsLocationErrorAlignmentTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `retry label starts at the status text left edge`() {
    compose.setContent {
      AppTheme { Surface { LocationSection(null, "Berlin", LocationSearchUi.Error, {}) } }
    }
    compose.waitForIdle()

    val status =
      compose
        .onNodeWithTag(PlaceSheetTags.LOCATION_ERROR_TEXT, useUnmergedTree = true)
        .fetchSemanticsNode()
    val label =
      compose
        .onNodeWithTag(PlaceSheetTags.RETRY_LOCATION_LABEL, useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue(
      "retry label ${label.boundsInRoot.left} differs from status ${status.boundsInRoot.left}",
      abs(label.boundsInRoot.left - status.boundsInRoot.left) <= 1f,
    )

    val button = compose.onNodeWithTag(PlaceSheetTags.RETRY_LOCATION).fetchSemanticsNode()
    val requiredHeight = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(
      "retry touch target is too short: ${button.boundsInRoot}",
      button.boundsInRoot.height >= requiredHeight - 1f,
    )
  }
}
