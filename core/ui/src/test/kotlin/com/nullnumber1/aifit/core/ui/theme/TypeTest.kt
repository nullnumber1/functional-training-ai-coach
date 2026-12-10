package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.sp
import com.nullnumber1.aifit.core.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/** DESIGN.md: content roles use the bundled variable face, interface roles stay on Roboto. */
class TypeTest {
  private val contentStyles =
    listOf(
      "displayLarge" to AppTypography.displayLarge,
      "displayMedium" to AppTypography.displayMedium,
      "displaySmall" to AppTypography.displaySmall,
      "headlineLarge" to AppTypography.headlineLarge,
      "headlineMedium" to AppTypography.headlineMedium,
      "headlineSmall" to AppTypography.headlineSmall,
      "titleLarge" to AppTypography.titleLarge,
      "displayLargeEmphasized" to AppTypography.displayLargeEmphasized,
      "displayMediumEmphasized" to AppTypography.displayMediumEmphasized,
      "displaySmallEmphasized" to AppTypography.displaySmallEmphasized,
      "headlineLargeEmphasized" to AppTypography.headlineLargeEmphasized,
      "headlineMediumEmphasized" to AppTypography.headlineMediumEmphasized,
      "headlineSmallEmphasized" to AppTypography.headlineSmallEmphasized,
      "titleLargeEmphasized" to AppTypography.titleLargeEmphasized,
    )

  private val interfaceStyles =
    listOf(
      "titleMedium" to AppTypography.titleMedium,
      "titleSmall" to AppTypography.titleSmall,
      "bodyLarge" to AppTypography.bodyLarge,
      "bodyMedium" to AppTypography.bodyMedium,
      "bodySmall" to AppTypography.bodySmall,
      "labelLarge" to AppTypography.labelLarge,
      "labelMedium" to AppTypography.labelMedium,
      "labelSmall" to AppTypography.labelSmall,
      "titleMediumEmphasized" to AppTypography.titleMediumEmphasized,
      "titleSmallEmphasized" to AppTypography.titleSmallEmphasized,
      "bodyLargeEmphasized" to AppTypography.bodyLargeEmphasized,
      "bodyMediumEmphasized" to AppTypography.bodyMediumEmphasized,
      "bodySmallEmphasized" to AppTypography.bodySmallEmphasized,
      "labelLargeEmphasized" to AppTypography.labelLargeEmphasized,
      "labelMediumEmphasized" to AppTypography.labelMediumEmphasized,
      "labelSmallEmphasized" to AppTypography.labelSmallEmphasized,
    )

  private val numerals = Numerals()

  private val numeralsStyles =
    listOf(
      "timerRing" to numerals.timerRing,
      "timerMedium" to numerals.timerMedium,
      "metric" to numerals.metric,
      "stat" to numerals.stat,
      "chip" to numerals.chip,
    )

  @Test
  fun `content styles use Roboto Flex resource with weight and optical size axes`() =
    contentStyles.forEach { (name, style) ->
      assertRobotoFlexAxes(name, style)
    }

  @Test
  fun `numerals use Roboto Flex optical size of their own font size and tabular figures`() =
    numeralsStyles.forEach { (name, style) ->
      assertRobotoFlexAxes(name, style)
      assertEquals("tnum", style.fontFeatureSettings, name)
    }

  @Test
  fun `numerals optical size stays inside Roboto Flex range`() =
    listOf(0f, 8f, 40f, 144f, 200f).forEach { size ->
      val style = TextStyle(fontSize = size.sp).withNumeralsOpsz()
      val family = assertIs<FontListFontFamily>(style.fontFamily)
      val axes = family.fonts.first().variationSettings.settings.associateBy { it.axisName }
      assertEquals(size.coerceIn(8f, 144f), axes.getValue("opsz").toVariationValue(null))
    }

  @Test
  fun `interface styles keep the default Roboto face`() = interfaceStyles.forEach { (name, style) ->
    assertFalse(style.fontFamily is FontListFontFamily, name)
  }

  private fun assertRobotoFlexAxes(name: String, style: TextStyle) {
    val family = assertIs<FontListFontFamily>(style.fontFamily, name)
    assertFalse(family.fonts.isEmpty(), name)
    family.fonts.forEach { font ->
      val resource = assertIs<ResourceFont>(font, name)
      assertEquals(R.font.roboto_flex_variable, resource.resId, name)
    }
    val font = family.fonts.first { it.weight == style.fontWeight }
    val axes = font.variationSettings.settings.associateBy { it.axisName }
    val weight = checkNotNull(font.weight) { "$name font has no weight" }
    assertEquals(style.fontWeight, weight, name)
    assertEquals(weight.weight.toFloat(), axes.getValue("wght").toVariationValue(null), name)
    assertEquals(style.fontSize.value, axes.getValue("opsz").toVariationValue(null), name)
  }
}
