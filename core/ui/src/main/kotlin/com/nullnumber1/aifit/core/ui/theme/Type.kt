package com.nullnumber1.aifit.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nullnumber1.aifit.core.ui.R

private val CONTENT_WEIGHTS =
  listOf(
    FontWeight.Thin,
    FontWeight.ExtraLight,
    FontWeight.Light,
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold,
    FontWeight.Black,
  )

/**
 * Roboto for interface text, Roboto Flex for content headings (DESIGN.md, typography roles). The
 * variable font is bundled as a resource, so it works offline and Roborazzi renders the same face.
 */
internal val AppTypography: Typography =
  Typography().let { base ->
    base.copy(
      displayLarge = base.displayLarge.asContent(),
      displayMedium = base.displayMedium.asContent(),
      displaySmall = base.displaySmall.asContent(),
      headlineLarge = base.headlineLarge.asContent(),
      headlineMedium = base.headlineMedium.asContent(),
      headlineSmall = base.headlineSmall.asContent(),
      titleLarge = base.titleLarge.asContent(),
      displayLargeEmphasized = base.displayLargeEmphasized.asContent(),
      displayMediumEmphasized = base.displayMediumEmphasized.asContent(),
      displaySmallEmphasized = base.displaySmallEmphasized.asContent(),
      headlineLargeEmphasized = base.headlineLargeEmphasized.asContent(),
      headlineMediumEmphasized = base.headlineMediumEmphasized.asContent(),
      headlineSmallEmphasized = base.headlineSmallEmphasized.asContent(),
      titleLargeEmphasized = base.titleLargeEmphasized.asContent(),
    )
  }

/**
 * A family resolves by weight, so every file entry carries both axes explicitly: `wght` matches its
 * [Font.weight], `opsz` follows the style's font size in sp (Roboto Flex supports 8..144).
 */
private fun TextStyle.asContent(): TextStyle = copy(fontFamily = contentFontFamily(fontSize.value))

private fun contentFontFamily(opsz: Float): FontFamily =
  FontFamily(
    *CONTENT_WEIGHTS.map { weight ->
        Font(
          resId = R.font.roboto_flex_variable,
          weight = weight,
          variationSettings =
            FontVariation.Settings(
              FontVariation.weight(weight.weight),
              FontVariation.Setting("opsz", opsz),
            ),
        )
      }
      .toTypedArray(),
  )

private const val MIN_NUMERAL_OPSZ = 8f
private const val MAX_NUMERAL_OPSZ = 144f

/**
 * A numeral style inherits the optical size of the content style it was copied from. Rebuild the
 * family from its own font size instead: a 112 sp clock must not be cut at 57 sp. Roboto Flex
 * supports optical sizes 8..144. Internal so the range clamp can be pinned by TypeTest.
 */
internal fun TextStyle.withNumeralsOpsz(): TextStyle =
  copy(fontFamily = contentFontFamily(fontSize.value.coerceIn(MIN_NUMERAL_OPSZ, MAX_NUMERAL_OPSZ)))

/** Numerals copied from the display styles, with tabular figures so digits don't jump. */
@Immutable
data class Numerals(
  /** Clock inside the timer ring, sized to fit `Sizes.timerRing`. */
  val timerRing: TextStyle =
    AppTypography.displayLarge
      .copy(
        fontSize = 72.sp,
        lineHeight = 72.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
      )
      .withNumeralsOpsz(),
  val timerMedium: TextStyle =
    AppTypography.displayMedium
      .copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
      .withNumeralsOpsz(),
  val metric: TextStyle =
    AppTypography.titleLarge.copy(fontFeatureSettings = "tnum").withNumeralsOpsz(),
  /** Number of a `StatTile`: large and heavy, the unit sits under it in `labelMedium`. */
  val stat: TextStyle =
    AppTypography.headlineMedium
      .copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
      .withNumeralsOpsz(),
  /** Number inside a `DoseChip`, next to its unit word. */
  val chip: TextStyle =
    AppTypography.labelLarge
      .copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
      .withNumeralsOpsz(),
)
