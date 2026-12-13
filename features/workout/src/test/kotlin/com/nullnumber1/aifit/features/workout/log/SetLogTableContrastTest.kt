package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.PhaseColors
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.phaseColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The log headings, exercise names and the heading check icon sit straight on the phase-tinted run
 * screen, so they must follow [LocalContentColor] instead of `onSurface`. Same WCAG 2.x formula as
 * the `ContrastTest` helper in `:core:ui`; here it is applied to the real rendered colours of this
 * table in every run phase, palette and scheme.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SetLogTableContrastTest {

  @get:Rule val compose = createComposeRule()

  private lateinit var current: MutableState<ContrastCase>

  @Test
  fun `table text and icons keep AA contrast in every phase palette and scheme`() {
    val first = paletteColorScheme(AppPalette.Classic, dark = false)
    current = mutableStateOf(ContrastCase(first, phaseColors(first, RunPhase.Work)))
    compose.setContent {
      MaterialTheme(colorScheme = current.value.scheme) {
        Surface(color = current.value.colors.container) {
          CompositionLocalProvider(LocalContentColor provides current.value.colors.content) {
            SetLogTable(
              rows =
                listOf(
                  SetRowUi(0, 0, EXERCISE, 60.0, 5, 60.0, 5, true),
                  SetRowUi(0, 1, EXERCISE, 60.0, 5, 62.5, 5, true),
                ),
              onTap = {},
              onLongPress = {},
            )
          }
        }
      }
    }
    val failures = mutableListOf<String>()
    AppPalette.entries.forEach { checkPalette(it, failures) }
    assertTrue(failures.isEmpty(), failures.joinToString("\n"))
  }

  private fun checkPalette(palette: AppPalette, failures: MutableList<String>) {
    listOf(false, true).forEach { dark ->
      if (dark) {
        checkScheme(palette, dark, pureBlack = false, failures)
        // Pure black only changes dark mode; a light pure-black scheme does not exist.
        checkScheme(palette, dark, pureBlack = true, failures)
      } else {
        checkScheme(palette, dark = false, pureBlack = false, failures)
      }
    }
  }

  private fun checkScheme(
    palette: AppPalette,
    dark: Boolean,
    pureBlack: Boolean,
    failures: MutableList<String>,
  ) {
    val scheme = paletteColorScheme(palette, dark, pureBlack)
    RunPhase.entries.forEach { phase ->
      checkPhase(palette, dark, pureBlack, scheme, phase, failures)
    }
  }

  private fun checkPhase(
    palette: AppPalette,
    dark: Boolean,
    pureBlack: Boolean,
    scheme: ColorScheme,
    phase: RunPhase,
    failures: MutableList<String>,
  ) {
    current.value = ContrastCase(scheme, phaseColors(scheme, phase))
    compose.waitForIdle()
    val name =
      "${palette.name}/${if (dark) "dark" else "light"}" +
        "${if (pureBlack) "+black" else ""}/${phase.name}"
    val container = current.value.colors.container
    HEADING_TAGS.forEach { tag ->
      check(tag, headingColor(tag), container, AA_TEXT, name, failures)
    }
    check("exercise name", textColor(EXERCISE), container, AA_TEXT, name, failures)
    check("heading check icon", iconColor(container), container, AA_GRAPHICS, name, failures)
  }

  private fun check(
    what: String,
    foreground: Color,
    container: Color,
    required: Double,
    name: String,
    failures: MutableList<String>,
  ) {
    val ratio = contrast(foreground, container)
    if (ratio < required) {
      failures += "$name $what %.2f:1 is below $required:1".format(ratio)
    }
  }

  /** Colour actually drawn in a Text, read from its layout instead of from a scheme role. */
  private fun textColor(text: String): Color {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onNodeWithText(text)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertTrue(laidOut == true, "no text layout for $text")
    return results.single().layoutInput.style.color
  }

  private fun headingColor(tag: String): Color {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      compose
        .onNodeWithTag(tag)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    assertTrue(laidOut == true, "no text layout for $tag")
    return results.single().layoutInput.style.color
  }

  /** The icon has no colour in semantics, so find its glyph pixel farthest from the background. */
  private fun iconColor(container: Color): Color {
    val label =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.log_column_done)
    val bitmap = compose.onNodeWithContentDescription(label).captureToImage().asAndroidBitmap()
    var best = Color.Unspecified
    var bestDistance = -1f
    for (y in 0 until bitmap.height) {
      for (x in 0 until bitmap.width) {
        val pixel = Color(bitmap.getPixel(x, y))
        val distance =
          abs(pixel.red - container.red) +
            abs(pixel.green - container.green) +
            abs(pixel.blue - container.blue)
        if (distance > bestDistance) {
          bestDistance = distance
          best = pixel
        }
      }
    }
    assertTrue(bestDistance > 0f, "heading check icon was not drawn")
    return best
  }

  /** Relative luminance of linearised sRGB and the (L1 + 0.05) / (L2 + 0.05) ratio. */
  private fun contrast(a: Color, b: Color): Double {
    val la = a.luminance().toDouble()
    val lb = b.luminance().toDouble()
    return (max(la, lb) + FLARE) / (min(la, lb) + FLARE)
  }

  private data class ContrastCase(val scheme: ColorScheme, val colors: PhaseColors)

  private companion object {
    const val EXERCISE = "Back squat"
    val HEADING_TAGS = listOf("set_log_head_0", "set_log_head_1", "set_log_head_2")
    const val AA_TEXT = 4.5
    const val AA_GRAPHICS = 3.0
    const val FLARE = 0.05
  }
}
