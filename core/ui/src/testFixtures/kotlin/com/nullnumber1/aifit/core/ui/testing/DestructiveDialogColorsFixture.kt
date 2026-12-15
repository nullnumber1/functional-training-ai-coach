package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import kotlin.math.pow
import kotlin.math.sqrt

/** Colour drawn by a text node, not the colour declared on its button. */
fun ComposeTestRule.textColor(text: String): Color {
  val results = mutableListOf<TextLayoutResult>()
  val laidOut =
    onNodeWithText(text)
      .fetchSemanticsNode()
      .config[SemanticsActions.GetTextLayoutResult]
      .action
      ?.invoke(results)
  check(laidOut == true) { "No text layout result for $text" }
  return results.single().layoutInput.style.color
}

/**
 * Checks both destructive-confirmation button colours and the distance between them. The dismiss
 * role is neutral while the confirm role is `error`; Material 3 derives those two roles at nearly
 * equal luminance, so a WCAG 3:1 ratio between them is not reachable in any app palette. The
 * measured ratio is reported for each palette and mode instead, and the separation is guarded by a
 * CIE76 colour distance (issue #347, clarification 1).
 */
fun assertDestructiveDialogButtonColors(
  dismiss: Color,
  confirm: Color,
  expectedDismiss: Color,
  expectedConfirm: Color,
  palette: AppPalette,
  mode: ThemeMode,
) {
  check(dismiss == expectedDismiss) {
    "dismiss, $palette $mode: expected $expectedDismiss but was $dismiss"
  }
  check(confirm == expectedConfirm) {
    "confirm, $palette $mode: expected $expectedConfirm but was $confirm"
  }
  val distance = colorDistance(dismiss, confirm)
  check(distance >= MIN_COLOR_DISTANCE) {
    "dismiss and confirm are %.1f CIE76 apart in $palette $mode, below $MIN_COLOR_DISTANCE"
      .format(distance)
  }
  println(
    "Destructive dialog colors, $palette $mode: WCAG %.3f:1, CIE76 %.1f"
      .format(contrastRatio(dismiss, confirm), distance),
  )
}

/** CIE76 distance in Lab: a deterministic chromatic difference between the two roles. */
private fun colorDistance(a: Color, b: Color): Double {
  val (l1, a1, b1) = a.toLab()
  val (l2, a2, b2) = b.toLab()
  return sqrt((l1 - l2).pow(2) + (a1 - a2).pow(2) + (b1 - b2).pow(2))
}

private fun Color.toLab(): Triple<Double, Double, Double> {
  fun channel(value: Float): Double {
    val c = value.toDouble()
    return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
  }
  val r = channel(red)
  val g = channel(green)
  val bl = channel(blue)
  val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * bl) / 0.95047
  val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * bl
  val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * bl) / 1.08883
  fun f(t: Double) = if (t > 0.008856) t.pow(1.0 / 3.0) else 7.787 * t + 16.0 / 116.0
  val fx = f(x)
  val fy = f(y)
  val fz = f(z)
  return Triple(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
}

private const val MIN_COLOR_DISTANCE = 25.0
