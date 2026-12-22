package com.nullnumber1.aifit.features.history.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance test of #710, criterion 7: a long For Time result keeps the layout invariants of the
 * detail screen at the largest font in Russian on the narrowest width. No golden is recorded here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MetconResultLayoutAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a long for time result keeps the detail layout invariants`() {
    val matrix = LayoutMatrix(fontScale = 2f, localeTag = "ru", widthDp = 320)
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface {
            HistoryDetailScreen(
              metconDetail(BlockFormat.ForTime, metconResult(rounds = 0, timeSec = 754)),
              onBack = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()

    compose.assertLayoutInvariants(compose.onRoot())
  }
}
