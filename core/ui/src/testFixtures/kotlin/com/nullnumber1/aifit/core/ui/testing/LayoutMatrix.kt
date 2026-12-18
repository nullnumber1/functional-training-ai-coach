package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * A JUnit parameter source for the font scale, locale and width combinations that most often break
 * a layout. Wrap the screen under test in [Content] so every case is driven by the same
 * `DeviceConfigurationOverride` chain instead of a separate Robolectric qualifier per test.
 */
class LayoutMatrix(
  val fontScale: Float,
  val localeTag: String,
  val widthDp: Int,
) {
  @Composable
  fun Content(content: @Composable () -> Unit) {
    DeviceConfigurationOverride(
      DeviceConfigurationOverride.FontScale(fontScale) then
        DeviceConfigurationOverride.Locales(LocaleList(localeTag)) then
        DeviceConfigurationOverride.ForcedSize(DpSize(widthDp.dp, HEIGHT_DP.dp)),
    ) {
      content()
    }
  }

  override fun toString(): String = "font=$fontScale locale=$localeTag width=${widthDp}dp"

  companion object {
    const val HEIGHT_DP = 891

    /** System property that selects the subset of points returned by [cases]. */
    const val MATRIX_PROPERTY = "layout.matrix"

    const val FAST_MODE = "fast"
    const val FULL_MODE = "full"

    /**
     * Parameter arrays for a JUnit runner. Unset or [FAST_MODE] selects the two points that are
     * cheapest and most likely to break a layout; [FULL_MODE] selects every combination, ordered by
     * font scale, locale and width. Any other value is a configuration error.
     */
    @JvmStatic
    fun cases(): List<Array<Any>> =
      when (val mode = System.getProperty(MATRIX_PROPERTY) ?: FAST_MODE) {
        FAST_MODE -> FAST_CASES
        FULL_MODE ->
          FONT_SCALES.flatMap { scale ->
            LOCALES.flatMap { locale ->
              WIDTHS.map { width -> arrayOf<Any>(scale, locale, width) }
            }
          }
        else ->
          throw IllegalArgumentException(
            "Unsupported $MATRIX_PROPERTY=$mode; allowed values: $FAST_MODE, $FULL_MODE",
          )
      }

    private val FAST_CASES: List<Array<Any>> =
      listOf(arrayOf<Any>(2.0f, "ru", 320), arrayOf<Any>(1.0f, "en", 412))
    private val FONT_SCALES = listOf(1.0f, 1.3f, 1.5f, 1.75f, 2.0f)
    private val LOCALES = listOf("en", "ru", "en-XA")
    private val WIDTHS = listOf(320, 412)
  }
}
