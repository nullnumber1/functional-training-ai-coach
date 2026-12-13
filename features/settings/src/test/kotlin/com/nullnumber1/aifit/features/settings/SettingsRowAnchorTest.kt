package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertIslandRowAnchors
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Every settings row carries a ShapedIcon anchor. The guard compares all islands at once from their
 * semantics bounds: every measured headline shares one start x, each headline has an anchor to its
 * left, and every choice control below a headline starts at that headline's x. The checks hold both
 * for list rows and for rows whose control sits below the headline.
 */
@RunWith(AndroidJUnit4::class)
class SettingsRowAnchorTest {

  @get:Rule val compose = createComposeRule()

  // A tall viewport measures every row; a phone-height screen leaves the lower islands at zero
  // bounds, where an alignment check would say nothing.
  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h2400dp-xxhdpi")
  fun `English rows are anchored and aligned`() = checkRows()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h3600dp-xxhdpi", fontScale = 2f)
  fun `English rows are anchored and aligned at double font scale`() = checkRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h2400dp-xxhdpi")
  fun `Russian rows are anchored and aligned`() = checkRows()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h3600dp-xxhdpi", fontScale = 2f)
  fun `narrow Russian rows are anchored and aligned at double font scale`() = checkRows()

  private fun checkRows() {
    compose.setContent {
      AppTheme { Surface { NoOpSettingsContent(previewSettingsUiState, Modifier.fillMaxSize()) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertIslandRowAnchors()
  }
}
