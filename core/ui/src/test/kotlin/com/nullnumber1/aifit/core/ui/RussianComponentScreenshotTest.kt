package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.component.TimerRingPhase
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Russian chrome and the longest realistic data for every surface touched by the spacing audit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianComponentScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun timerRing() = capture("timer_ring_ru", ::TimerRingContent)

  @Test
  @Config(fontScale = 2f)
  fun timerRingDoubleFontScale() = capture("timer_ring_ru_font_2", ::TimerRingContent)

  @Test fun blockHeader() = capture("block_header_ru", ::BlockHeaderContent)

  @Test
  @Config(qualifiers = "ru-w411dp-h1400dp-xxhdpi", fontScale = 2f)
  fun blockHeaderDoubleFontScale() = capture("block_header_ru_font_2", ::BlockHeaderContent)

  @Test fun doseChip() = capture("dose_chip_ru", ::DoseChipContent)

  @Test
  @Config(fontScale = 2f)
  fun doseChipDoubleFontScale() = capture("dose_chip_ru_font_2", ::DoseChipContent)

  @Test fun sectionHeader() = capture("section_header_ru", ::SectionHeaderContent)

  @Test
  @Config(fontScale = 2f)
  fun sectionHeaderDoubleFontScale() = capture("section_header_ru_font_2", ::SectionHeaderContent)

  @Test fun choiceRow() = capture("choice_row_ru", ::ChoiceRowContent)

  @Test
  @Config(fontScale = 2f)
  fun choiceRowDoubleFontScale() = capture("choice_row_ru_font_2", ::ChoiceRowContent)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun choiceRowNarrowDoubleFontScale() = capture("choice_row_ru_w360_font_2", ::ChoiceRowContent)

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi")
  fun errorState() = capture("error_state_ru_w360", ::ErrorStateContent)

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi", fontScale = 2f)
  fun errorStateDoubleFontScale() = capture("error_state_ru_w360_font_2", ::ErrorStateContent)

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi")
  fun emptyState() = capture("empty_state_ru_w360", ::EmptyStateContent)

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi", fontScale = 2f)
  fun emptyStateDoubleFontScale() = capture("empty_state_ru_w360_font_2", ::EmptyStateContent)

  private fun capture(name: String, content: @Composable () -> Unit) {
    compose.setContent { AppTheme { Surface { content() } } }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  @Composable
  private fun TimerRingContent() {
    TimerRing(
      progress = 0.62f,
      remaining = 65.seconds,
      phaseLabel = stringResource(R.string.timer_ring_work),
      round = 12 to 12,
      phase = TimerRingPhase.Work,
    )
  }

  @Composable
  private fun BlockHeaderContent() {
    Column {
      BlockHeader(
        kind = BlockKind.Metcon,
        format = BlockFormat.Intervals,
        timerParts =
          listOf(
            DosePart("12", stringResource(R.string.dose_unit_minutes)),
            DosePart("90", stringResource(R.string.dose_unit_seconds_rest)),
          ),
        state = BlockHeaderState.Current,
      )
      BlockHeader(
        kind = BlockKind.Strength,
        format = BlockFormat.ForTime,
        timerParts = listOf(DosePart("20", stringResource(R.string.dose_unit_minutes_rest))),
        state = BlockHeaderState.Locked,
      )
    }
  }

  @Composable
  private fun DoseChipContent() {
    Column {
      DoseChipRow(
        listOf(
          DosePart("3", stringResource(R.string.dose_unit_kg)),
          DosePart("12", stringResource(R.string.dose_unit_minutes)),
          DosePart("7", stringResource(R.string.dose_unit_rpe), unitFirst = true),
        ),
      )
      DoseChip(
        DosePart("7", stringResource(R.string.dose_unit_rpe), unitFirst = true),
        rollNumbers = true,
      )
      DoseChip(DosePart("60", stringResource(R.string.dose_unit_kg)), rollNumbers = true)
    }
  }

  @Composable
  private fun SectionHeaderContent() {
    SectionHeader(title = "Упражнения с дополнительным оборудованием", count = 12)
  }

  @Composable
  private fun ChoiceRowContent() {
    ChoiceRow(
      headline = stringResource(R.string.label_equipment_barbell),
      options = EquipmentStatus.entries,
      selected = EquipmentStatus.Unverified,
      optionLabel = { stringResource(it.labelRes()) },
      onSelect = {},
    )
  }

  @Composable
  private fun ErrorStateContent() {
    ErrorState(
      title = "Не удалось загрузить тренировку",
      body =
        "Проверьте подключение к сети и попробуйте ещё раз. Если ошибка повторится, " +
          "сохраните результат и повторите попытку позже.",
      onRetry = {},
    )
  }

  @Composable
  private fun EmptyStateContent() {
    EmptyState(
      title = "Пока нет тренировок",
      body = "Создайте первую тренировку, чтобы увидеть здесь план, упражнения и результаты.",
      icon = AppIcons.Dumbbell,
    )
  }
}
