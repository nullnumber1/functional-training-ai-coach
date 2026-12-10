package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.component.StatTileFlowRow
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockHeaderScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "block_header_light")

  @Test fun dark() = capture(ThemeMode.Dark, "block_header_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1400dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() = capture(ThemeMode.Light, "block_header_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1400dp-xxhdpi", fontScale = 2f)
  fun largeFontDark() = capture(ThemeMode.Dark, "block_header_large_font_dark")

  private fun capture(mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          Column(
            modifier = Modifier.fillMaxWidth().padding(AppTheme.spacing.l),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.l),
          ) {
            BlockHeader(
              kind = BlockKind.Metcon,
              format = BlockFormat.Intervals,
              timerParts =
                listOf(
                  DosePart("4", "rounds"),
                  DosePart("1", "min", followers = listOf(DoseSegment("30", "s work"))),
                  DosePart("1", "min", followers = listOf(DoseSegment("15", "s rest"))),
                ),
              state = BlockHeaderState.Current,
            )
            BlockHeader(
              kind = BlockKind.Strength,
              format = BlockFormat.ForTime,
              timerParts = listOf(DosePart("10", "min cap")),
              state = BlockHeaderState.Locked,
            )
            BlockHeader(
              kind = BlockKind.Warmup,
              format = BlockFormat.Emom,
              timerParts = listOf(DosePart("10", "rounds"), DosePart("1", "min each")),
              state = BlockHeaderState.Completed,
            )
            StatTileFlowRow(
              listOf(
                DosePart("8", "rounds"),
                DosePart("40", "s work"),
                DosePart("20", "s rest"),
              ),
            )
          }
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
