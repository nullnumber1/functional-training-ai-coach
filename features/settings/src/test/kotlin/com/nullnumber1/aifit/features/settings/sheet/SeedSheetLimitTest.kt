package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field keeps its end (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SeedSheetLimitTest {
  @get:Rule val compose = createComposeRule()

  private var seed by mutableStateOf("")

  @Test
  fun `the text about you and your goals keeps its end`() {
    compose.setContent {
      AppTheme { Surface { SeedSheetContent(seed, { seed = it }, onSave = {}) } }
    }
    compose.waitForIdle()

    compose.onNode(hasSetTextAction()).assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH) {
      compose.waitForIdle()
    }
  }
}
