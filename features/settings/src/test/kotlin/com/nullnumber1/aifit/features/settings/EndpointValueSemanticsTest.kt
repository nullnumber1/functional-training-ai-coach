package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class EndpointValueSemanticsTest {
  @get:Rule val compose = createComposeRule()

  /** TalkBack reads the access tree: the endpoint must be one value, not one text per segment. */
  @Test
  fun `base URL row exposes the whole endpoint as one accessibility text`() {
    val baseUrl = "https://api.anthropic.com/v1/"
    compose.setContent {
      AppTheme {
        Surface {
          NoOpSettingsContent(
            state = previewSettingsUiState.copy(baseUrl = baseUrl),
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
    compose.waitForIdle()

    val rowTexts =
      compose
        .onNodeWithText("Base URL")
        .fetchSemanticsNode()
        .config
        .getOrNull(SemanticsProperties.Text)
        ?.map { it.toString() }
        .orEmpty()
    assertTrue("Base URL is missing from the row", "Base URL" in rowTexts)
    assertEquals("endpoint is not one row text", 1, rowTexts.count { it == baseUrl })

    val accessTexts = compose.onRoot().fetchSemanticsNode().mergedTexts()
    assertTrue("endpoint is missing from the access tree", baseUrl in accessTexts)
    listOf("https:/", "/", "api.anthropic.com/", "v1/").forEach { segment ->
      assertFalse("segment is still exposed: $segment", segment in accessTexts)
    }
  }

  private fun SemanticsNode.mergedTexts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.toString() } +
      children.flatMap { it.mergedTexts() }
}
