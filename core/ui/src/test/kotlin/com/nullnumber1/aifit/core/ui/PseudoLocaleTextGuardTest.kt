package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The guard sees a literal even next to resource text, and accepts explicitly allowed content. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
class PseudoLocaleTextGuardTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a literal text is reported by name`() {
    compose.setContent {
      MaterialTheme {
        Text("Hello")
        Text(stringResource(R.string.timer_ring_work))
      }
    }

    val failure = assertFailsWith<IllegalStateException> { assertAllTextFromResources(compose) }
    val message = failure.message
    assertNotNull(message)
    assertTrue(message.contains("Hello"), message)
    assertEquals(1, message.lines().count { it.startsWith("- ") }, message)
  }

  @Test
  fun `resource text is accepted`() {
    compose.setContent { MaterialTheme { Text(stringResource(R.string.timer_ring_work)) } }

    assertAllTextFromResources(compose)
  }

  @Test
  fun `an explicitly named non resource text is accepted`() {
    compose.setContent {
      MaterialTheme {
        Text("42")
        Text(stringResource(R.string.timer_ring_work))
      }
    }

    assertAllTextFromResources(compose, allow = { text -> text == "42" })
  }
}
