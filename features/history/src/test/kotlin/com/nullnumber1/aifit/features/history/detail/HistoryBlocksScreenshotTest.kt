package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ENGLISH = "en-w411dp-h1800dp-xxhdpi"
private const val RUSSIAN = "ru-w411dp-h1800dp-xxhdpi"

/** Gaps between the blocks of a finished workout and the captions of their timers (#643). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = ENGLISH)
class HistoryBlocksScreenshotTest {
  @get:Rule val compose = createComposeRule()

  /** One block per caption: a duration, a time cap and an interval timer. */
  private val content =
    sampleDetailContent.copy(
      rationale = "",
      checkin = null,
      edits = emptyList(),
      blocks =
        listOf(
          block(BlockKind.Metcon, BlockFormat.Amrap, noTimer.copy(durationSec = 840)),
          block(BlockKind.Strength, BlockFormat.ForTime, noTimer.copy(timeCapSec = 600)),
          block(BlockKind.Mobility, BlockFormat.Emom, noTimer.copy(intervalSec = 60, rounds = 10)),
        ),
    )

  @Test fun englishLight() = capture(ThemeMode.Light, "history_detail_blocks_light")

  @Test fun englishDark() = capture(ThemeMode.Dark, "history_detail_blocks_dark")

  @Test
  @Config(fontScale = 2f)
  fun englishDoubleFontLight() = capture(ThemeMode.Light, "history_detail_blocks_double_font_light")

  @Test
  @Config(fontScale = 2f)
  fun englishDoubleFontDark() = capture(ThemeMode.Dark, "history_detail_blocks_double_font_dark")

  @Test
  @Config(qualifiers = RUSSIAN)
  fun russianLight() = capture(ThemeMode.Light, "history_detail_blocks_ru_light")

  @Test
  @Config(qualifiers = RUSSIAN)
  fun russianDark() = capture(ThemeMode.Dark, "history_detail_blocks_ru_dark")

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun russianDoubleFontLight() =
    capture(ThemeMode.Light, "history_detail_blocks_ru_double_font_light")

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun russianDoubleFontDark() = capture(ThemeMode.Dark, "history_detail_blocks_ru_double_font_dark")

  private fun block(kind: BlockKind, format: BlockFormat, timer: TimerSpec): DetailBlockUi {
    val sample = sampleDetailContent.blocks.last()
    return sample.copy(kind = kind, format = format, timer = timer, metconResult = null)
  }

  private fun capture(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { HistoryDetailScreen(content, {}) } } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private companion object {
    val noTimer = TimerSpec(null, null, null, null, null, null)
  }
}
