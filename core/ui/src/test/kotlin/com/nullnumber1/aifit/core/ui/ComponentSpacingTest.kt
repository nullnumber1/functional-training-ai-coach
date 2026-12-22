package com.nullnumber1.aifit.core.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.BLOCK_HEADER_BADGES
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.component.ChoiceButtonGroupTags
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.component.TimerRing
import com.nullnumber1.aifit.core.ui.component.TimerRingPart
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import kotlin.time.Duration.Companion.seconds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Layout invariants of the shared components from the 11.12 UI audit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ComponentSpacingTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @Before
  fun freezeRolls() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  // Item 1: clock digits and their unit share a baseline in every locale and text scale.

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `clock value and unit share a baseline`() = assertClockBaselines()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `clock value and unit share a baseline in russian`() = assertClockBaselines()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `clock value and unit share a baseline at double font scale`() = assertClockBaselines()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `clock value and unit share a baseline in russian at double font scale`() =
    assertClockBaselines()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `clock unit rises to the digit baseline while rolling`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    val parts = mutableListOf<Pair<TimerRingPart, Rect>>()
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            onPartBounds = { part, bounds -> parts += part to bounds },
          )
        }
      }
    }
    compose.waitForIdle()
    val value = parts.first { it.first == TimerRingPart.Value }.second
    val unit = parts.first { it.first == TimerRingPart.Unit }.second
    assertTrue(
      "unit bottom ${unit.bottom} does not rise above the digit bottom ${value.bottom}",
      value.bottom - unit.bottom > 0f,
    )
  }

  private fun assertClockBaselines() {
    val parts = mutableListOf<Pair<TimerRingPart, Rect>>()
    val layouts = mutableListOf<TextLayoutResult>()
    compose.setContent {
      AppTheme {
        Surface {
          TimerRing(
            progress = 0.62f,
            remaining = 65.seconds,
            phaseLabel = stringResource(R.string.timer_ring_work),
            onPartBounds = { part, bounds -> parts += part to bounds },
            onClockLayout = { layouts += it },
          )
        }
      }
    }
    compose.waitForIdle()
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pairs =
      listOf(
        "1" to context.getString(R.string.timer_unit_minutes),
        "5" to context.getString(R.string.timer_unit_seconds),
      )
    val byText = layouts.associateBy { it.layoutInput.text.toString() }
    val tolerance = with(compose.density) { AppTheme.spacing.xs.toPx() }
    val values =
      parts.filter { it.first == TimerRingPart.Value }.map { it.second }.sortedBy { it.left }
    val units =
      parts.filter { it.first == TimerRingPart.Unit }.map { it.second }.sortedBy { it.left }
    pairs.forEachIndexed { index, (value, unit) ->
      val valueBounds = values[index]
      val unitBounds = units[index]
      val valueLayout = checkNotNull(byText[value]) { "no layout for $value" }
      val unitLayout = checkNotNull(byText[unit]) { "no layout for $unit" }
      val valueBaseline = valueBounds.top + valueLayout.getLineBaseline(0)
      val unitBaseline = unitBounds.top + unitLayout.getLineBaseline(0)
      assertTrue(
        "$value and $unit baselines differ by ${valueBaseline - unitBaseline}px",
        kotlin.math.abs(valueBaseline - unitBaseline) <= tolerance,
      )
    }
  }

  // Item 2: the block title keeps a gap above the status badges.

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `block title clears the badges`() = assertBlockTitleGap()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `block title clears the badges in russian`() = assertBlockTitleGap()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `block title clears the badges at double font scale`() = assertBlockTitleGap()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `block title clears the badges in russian at double font scale`() = assertBlockTitleGap()

  private fun assertBlockTitleGap() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val title = context.getString(BlockKind.Metcon.labelRes())
    compose.setContent {
      AppTheme {
        Surface {
          BlockHeader(
            kind = BlockKind.Metcon,
            format = BlockFormat.Intervals,
            timerParts = listOf(DosePart("4", context.getString(R.string.dose_unit_minutes))),
            state = BlockHeaderState.Current,
          )
        }
      }
    }
    val titleBounds =
      compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val badges =
      compose
        .onNodeWithTag(BLOCK_HEADER_BADGES, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val gap = badges.top - titleBounds.bottom
    val minGap = with(compose.density) { AppTheme.spacing.xs.toPx() }
    assertTrue("title to badges gap is $gap px, required $minGap", gap >= minGap - 1f)
  }

  // Item 3: a rolling unit is separated from its value in both reading orders.

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `rolling chip separates unit and value`() = assertRollingChipSpacing()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `rolling chip separates unit and value in russian`() = assertRollingChipSpacing()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rolling chip separates unit and value at double font scale`() = assertRollingChipSpacing()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `rolling chip separates unit and value in russian at double font scale`() =
    assertRollingChipSpacing()

  private fun assertRollingChipSpacing() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val rpe = context.getString(R.string.dose_unit_rpe)
    val kg = context.getString(R.string.dose_unit_kg)
    compose.setContent {
      AppTheme {
        Surface {
          Column {
            DoseChip(DosePart("7", rpe, unitFirst = true), rollNumbers = true)
            DoseChip(DosePart("60", kg), rollNumbers = true)
          }
        }
      }
    }
    val unitFirst = textOf(hasText(rpe, substring = true)) + textOf(hasText("7"))
    val unitLast = textOf(hasText("60")) + textOf(hasText(kg, substring = true))
    assertEquals(context.getString(R.string.value_with_unit, rpe, "7"), unitFirst)
    assertEquals(context.getString(R.string.value_with_unit, "60", kg), unitLast)
  }

  private fun textOf(matcher: SemanticsMatcher): String =
    compose
      .onNode(matcher, useUnmergedTree = true)
      .fetchSemanticsNode()
      .config
      .getOrNull(SemanticsProperties.Text)
      ?.joinToString("") { it.text } ?: ""

  // Item 4: a wrapped section title leaves the count on screen.

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `section title leaves room for the count`() =
    assertSectionHeader("Exercises with extra equipment")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `section title leaves room for the count in russian`() =
    assertSectionHeader("Упражнения с дополнительным оборудованием")

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `wrapped section title leaves room for the count`() =
    assertSectionHeader("Exercises with extra equipment", wrapped = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `wrapped russian section title leaves room for the count`() =
    assertSectionHeader("Упражнения с дополнительным оборудованием", wrapped = true)

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `wrapped russian section title keeps the count on a narrow screen`() =
    assertSectionHeader("Упражнения с дополнительным оборудованием", wrapped = true)

  private fun assertSectionHeader(title: String, wrapped: Boolean = false) {
    compose.setContent {
      AppTheme { Surface(Modifier.fillMaxWidth()) { SectionHeader(title, count = 3) } }
    }
    val titleBounds =
      compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val layout = textLayout(title)
    val lastLineRight = titleBounds.left + layout.getLineRight(layout.lineCount - 1)
    val badge =
      compose.onNodeWithText("3", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val badgeLeft = badge.left - with(compose.density) { AppTheme.spacing.s.toPx() }
    val screenWidth = compose.onRoot().fetchSemanticsNode().size.width.toFloat()
    val minGap = with(compose.density) { AppTheme.spacing.s.toPx() }
    assertTrue("title is off screen: $titleBounds", titleBounds.right <= screenWidth + 1f)
    assertTrue("count badge is off screen: $badge", badge.right <= screenWidth + 1f)
    assertTrue("title overlaps the count", badgeLeft - lastLineRight >= minGap - 1f)
    if (wrapped) {
      assertTrue("title did not wrap", layout.lineCount > 1)
    }
  }

  // Item 5: a wrapped choice label and its check keep a gap to the pill border.

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `choice label and check clear the pill`() = assertChoicePadding()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `choice label and check clear the pill in russian`() = assertChoicePadding()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `choice label and check clear the pill at double font scale`() = assertChoicePadding()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `wrapped russian choice label clears the pill at double font scale`() = assertChoicePadding()

  private fun assertChoicePadding() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val label = context.getString(EquipmentStatus.Unverified.labelRes())
    compose.setContent {
      AppTheme {
        ChoiceRow(
          headline = stringResource(R.string.label_equipment_barbell),
          options = EquipmentStatus.entries,
          selected = EquipmentStatus.Unverified,
          optionLabel = { stringResource(it.labelRes()) },
          onSelect = {},
        )
      }
    }
    val pill =
      compose
        .onNode(
          hasText(label) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val check =
      compose
        .onNodeWithTag(ChoiceButtonGroupTags.CHECK, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val text =
      compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val horizontal = with(compose.density) { AppTheme.spacing.s.toPx() }
    val vertical = with(compose.density) { AppTheme.spacing.xs.toPx() }
    assertTrue("check reaches the pill edge", check.left - pill.left >= horizontal - 1f)
    assertTrue("label reaches the trailing pill edge", pill.right - text.right >= horizontal - 1f)
    assertTrue("label reaches the top pill edge", text.top - pill.top >= vertical - 1f)
    assertTrue("label reaches the bottom pill edge", pill.bottom - text.bottom >= vertical - 1f)
    assertTrue("check overlaps the label", text.left - check.right >= 0f)
  }

  /** Wider content padding must not wrap a one-word option that used to fit. */
  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `short russian options stay on one line at double font scale`() {
    val options = listOf("Авто", "Светлая", "Тёмная")
    compose.setContent {
      AppTheme {
        ChoiceRow(
          headline = "Тема",
          options = options,
          selected = "Авто",
          optionLabel = { it },
          onSelect = {},
          // The settings screen adds the same outer padding before the island row.
          modifier = Modifier.padding(horizontal = AppTheme.spacing.l),
        )
      }
    }
    options.forEach { label ->
      assertEquals("'$label' wrapped", 1, textLayout(label).lineCount)
    }
  }

  // Item 6: state content scrolls on a narrow screen at double font scale.

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi", fontScale = 2f)
  fun `error state scrolls its content at double font scale`() = assertStateScroll(error = true)

  @Test
  @Config(qualifiers = "ru-w360dp-h640dp-xxhdpi", fontScale = 2f)
  fun `empty state scrolls its content at double font scale`() = assertStateScroll(error = false)

  private fun assertStateScroll(error: Boolean) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val body =
      "Подробное объяснение причины, которое занимает несколько строк на узком экране и " +
        "переходит на следующую строку при увеличенном размере текста до двух раз."
    compose.setContent {
      AppTheme {
        Surface {
          if (error) {
            ErrorState(
              title = "Не удалось загрузить тренировку",
              body = body,
              onRetry = {},
            )
          } else {
            EmptyState(title = "Пока нет тренировок", body = body, icon = AppIcons.Dumbbell)
          }
        }
      }
    }
    val target = if (error) context.getString(R.string.error_state_retry) else "Пока нет тренировок"
    compose.onNodeWithText(target, useUnmergedTree = true).performScrollTo()
    compose.onNodeWithText(target, useUnmergedTree = true).assertExists()
    if (error) {
      val button =
        compose
          .onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
          .fetchSemanticsNode()
      val minHeight = with(compose.density) { AppTheme.sizes.primaryAction.toPx() }
      assertTrue("retry button is shorter than the minimum", button.size.height >= minHeight)
    }
  }

  private fun textLayout(label: String): TextLayoutResult {
    val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val action = checkNotNull(node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("no layout for $label", action(layouts))
    return layouts.first()
  }
}
