package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertNoClippedSingleLineText
import com.nullnumber1.aifit.core.ui.testing.assertNoTouchingSiblings
import com.nullnumber1.aifit.core.ui.theme.AppTheme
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

  @Test
  fun `spaced buttons pass the sibling guard`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row(
            horizontalArrangement =
              androidx.compose.foundation.layout.Arrangement.spacedBy(AppTheme.spacing.l),
          ) {
            Button(onClick = {}) { Text("First button") }
            Button(onClick = {}) { Text("Second button") }
          }
        }
      }
    }
    compose.assertNoTouchingSiblings()
  }

  @Test
  fun `connected selectable group members are one composite control`() {
    compose.setContent {
      AppTheme {
        Surface {
          Row(Modifier.selectableGroup()) {
            RadioButton(selected = true, onClick = {})
            RadioButton(selected = false, onClick = {})
          }
        }
      }
    }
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
  fun `wrapped text passes the clipping guard`() {
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(40.dp)) { Text("A long line that wraps", maxLines = 2) } }
      }
    }
    compose.assertNoClippedSingleLineText()
  }
}
