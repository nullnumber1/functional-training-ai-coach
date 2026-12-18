package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Shared technique button: label, touch target and the blank-name rule. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueInfoButtonTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `it announces the technique and keeps a full touch target`() {
    var clicks = 0
    compose.setContent { AppTheme { TechniqueInfoButton("Back squat", { clicks++ }) } }

    val button = compose.onNodeWithContentDescription("Technique for Back squat")
    button.assertHasClickAction()
    val bounds = button.fetchSemanticsNode().boundsInRoot
    val touchTarget = with(compose.density) { 48.dp.toPx() }
    assertTrue(bounds.width >= touchTarget, "width ${bounds.width} is below $touchTarget")
    assertTrue(bounds.height >= touchTarget, "height ${bounds.height} is below $touchTarget")

    button.performClick()
    assertEquals(1, clicks)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the Russian label comes from the shared technique string`() {
    compose.setContent { AppTheme { TechniqueInfoButton("Приседания", {}) } }

    compose.onNodeWithContentDescription("Техника упражнения Приседания").assertExists()
  }

  @Test
  fun `a blank exercise name hides the button`() {
    compose.setContent { AppTheme { TechniqueInfoButton("", {}) } }

    compose.onAllNodesWithContentDescription("Technique for ").assertCountEquals(0)
  }
}
