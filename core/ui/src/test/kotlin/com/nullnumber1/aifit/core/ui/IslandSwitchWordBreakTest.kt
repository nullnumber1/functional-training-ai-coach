package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The switch gives way to a word that would otherwise break in the narrow row. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class IslandSwitchWordBreakTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `switch moves below a headline whose word would break`() {
    val word = "Оченьдлинноеслово"
    compose.setContent {
      AppTheme {
        Surface(Modifier.width(ROW_WIDTH_DP.dp)) {
          SwitchRow(
            headline = word,
            checked = false,
            onCheckedChange = {},
            modifier = Modifier.width(ROW_WIDTH_DP.dp),
          )
        }
      }
    }
    compose.waitForIdle()
    val headline = compose.onNodeWithText(word, useUnmergedTree = true).fetchSemanticsNode()
    val switches = compose.onAllNodes(isSwitch, useUnmergedTree = true)
    assertTrue("one switch expected", switches.fetchSemanticsNodes().size == 1)
    val switch = switches[0].fetchSemanticsNode()
    assertTrue(
      "switch must sit below the headline: ${switch.boundsInRoot} / ${headline.boundsInRoot}",
      switch.boundsInRoot.top >= headline.boundsInRoot.bottom - TOLERANCE,
    )
  }

  private companion object {
    const val ROW_WIDTH_DP = 150
    const val TOLERANCE = 1f
    val isSwitch =
      SemanticsMatcher("switch") { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
  }
}
