package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Today viewport ends over the pinned actions at every font scale. The content is longer than
 * the window, so the bottom edge really is faded when the check runs.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class TodayFadeEdgeTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(fontScale = 1f)
  fun `bottom fade meets the pinned actions at font scale one`() = checkBottomFade()

  @Test
  @Config(fontScale = 2f)
  fun `bottom fade meets the pinned actions at font scale two`() = checkBottomFade()

  private fun checkBottomFade() {
    compose.setContent {
      AppTheme { Surface { TodayScreen(ready(), {}, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
    compose.assertScrollEdgeFade(TodayActionTags.SCROLL, TodayActionTags.PINNED, FadeEdge.Bottom)
  }

  private fun ready() =
    TodayUiState.Ready(
      next =
        NextWorkoutUi(
          id = "synthetic",
          title = "Full body strength with a title long enough to wrap",
          estimatedMinutes = 45,
          blocks =
            List(10) { index ->
              BlockLine(
                BlockKind.entries[index % BlockKind.entries.size],
                BlockFormat.Flow,
                index + 1,
              )
            },
          inProgress = false,
        ),
      daysSinceLast = 3,
      generating = false,
      error = null,
    )
}
