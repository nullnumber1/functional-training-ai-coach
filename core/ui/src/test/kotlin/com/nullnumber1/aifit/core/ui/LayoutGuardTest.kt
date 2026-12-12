package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.FadeOverflowOrientation
import com.nullnumber1.aifit.core.ui.component.fadeOverflow
import com.nullnumber1.aifit.core.ui.testing.assertNoClippedSingleLineText
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertNoTouchingSiblings
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LayoutGuardTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `touching buttons are reported with texts and bounds`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row {
            Button(onClick = {}) { Text("First button") }
            Button(onClick = {}) { Text("Second button") }
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("touching buttons were accepted", failure)
    assertTrue(failure!!.message!!.contains("First button"))
    assertTrue(failure.message!!.contains("Second button"))
    assertTrue(failure.message!!.contains("Rect") || failure.message!!.contains("bounds"))
  }

  @Test fun `spaced buttons pass the sibling guard`() = assertButtons(AppTheme.spacing.l)

  @Test fun `two dp island rows pass the sibling guard`() = assertButtons(AppTheme.spacing.xxs)

  private fun assertButtons(gap: androidx.compose.ui.unit.Dp) {
    compose.setContent {
      AppTheme {
        Surface {
          Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Button(onClick = {}) { Text("First button") }
            Button(onClick = {}) { Text("Second button") }
          }
        }
      }
    }
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `touching selectable group members pass`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row(Modifier.selectableGroup()) {
            Box(
              Modifier.size(AppTheme.sizes.touchTarget)
                .selectable(selected = true) {}
                .testTag(
                  "first",
                ),
            )
            Box(
              Modifier.size(AppTheme.sizes.touchTarget)
                .selectable(selected = false) {}
                .testTag(
                  "second",
                ),
            )
          }
        }
      }
    }
    val first = compose.onNodeWithTag("first").fetchSemanticsNode().boundsInRoot
    val second = compose.onNodeWithTag("second").fetchSemanticsNode().boundsInRoot
    assertEquals("selectable members do not touch", first.right, second.left, 0.5f)
    assertEquals("selectable members are not aligned", first.top, second.top, 0.5f)
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `overlapping selectable group members are reported`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.selectableGroup()) {
            RadioButton(selected = true, onClick = {})
            RadioButton(selected = false, onClick = {})
          }
        }
      }
    }
    val failure = runCatching { compose.assertNoTouchingSiblings() }.exceptionOrNull()
    assertNotNull("overlapping selectable members were accepted", failure)
  }

  @Test
  fun `diagonal neighbours are not a spacing defect`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box {
            Button(
              onClick = {},
              modifier = Modifier.size(AppTheme.sizes.touchTarget).testTag("first"),
            ) {
              Text("First button")
            }
            Button(
              onClick = {},
              modifier =
                Modifier.padding(
                    start = AppTheme.sizes.touchTarget,
                    top = AppTheme.sizes.touchTarget,
                  )
                  .size(AppTheme.sizes.touchTarget)
                  .testTag("second"),
            ) {
              Text("Second button")
            }
          }
        }
      }
    }
    val first = compose.onNodeWithTag("first").fetchSemanticsNode().boundsInRoot
    val second = compose.onNodeWithTag("second").fetchSemanticsNode().boundsInRoot
    assertEquals("corners do not meet horizontally", first.right, second.left, 0.5f)
    assertEquals("corners do not meet vertically", first.bottom, second.top, 0.5f)
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `clipped single line text is reported`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(40.dp)) { Text("A long line that cannot fit", maxLines = 1) } }
      }
    }
    val failure = runCatching { compose.assertNoClippedSingleLineText() }.exceptionOrNull()
    assertNotNull("clipped text was accepted", failure)
    assertTrue(failure!!.message!!.contains("A long line that cannot fit"))
  }

  @Test
  fun `clipped label with fitting words is reported`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(120.dp)) { Text("Make the metcon harder", maxLines = 1) } }
      }
    }
    val failure = runCatching { compose.assertNoClippedSingleLineText() }.exceptionOrNull()
    assertNotNull("a label whose words fit but whose line does not was accepted", failure)
    assertTrue(failure!!.message!!.contains("Make the metcon harder"))
  }

  @Test
  fun `wrapped text passes the clipping guard`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(40.dp)) { Text("A long line that wraps", maxLines = 2) } }
      }
    }
    compose.assertNoClippedSingleLineText()
  }

  @Test
  fun `faded overflowing text passes the clipping guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(40.dp)) {
            Text(
              "A long line that cannot fit",
              maxLines = 1,
              modifier = Modifier.fadeOverflow(true, FadeOverflowOrientation.End),
            )
          }
        }
      }
    }
    compose.assertNoClippedSingleLineText()
  }

  @Test
  fun `a word split by a narrow text width is reported`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(20.dp)) { Text("Connection test") } }
      }
    }
    val failure = runCatching { compose.assertNoMidWordLineBreaks() }.exceptionOrNull()
    assertNotNull("a split word was accepted", failure)
    assertTrue(failure!!.message!!.contains("Connection"))
  }

  @Test
  fun `a break at a space passes the mid-word guard`() {
    compose.setContent {
      AppTheme { Surface { Box(Modifier.width(40.dp)) { Text("Test connection") } } }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a break after an existing hyphen passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Box(Modifier.fillMaxSize()) { Box(Modifier.width(40.dp)) { Text("long-term") } }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }

  @Test
  fun `a word wider than the screen passes the mid-word guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(40.dp)) {
            Text("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz")
          }
        }
      }
    }
    compose.assertNoMidWordLineBreaks()
  }
}
