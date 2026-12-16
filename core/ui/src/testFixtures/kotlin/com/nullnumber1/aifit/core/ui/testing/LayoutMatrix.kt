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

    /** Parameter arrays for a JUnit runner, ordered by font scale, locale and width. */
    @JvmStatic
    fun cases(): List<Array<Any>> = FONT_SCALES.flatMap { scale ->
      LOCALES.flatMap { locale -> WIDTHS.map { width -> arrayOf(scale, locale, width) } }
    }

    private val FONT_SCALES = listOf(1.0f, 1.3f, 1.5f, 1.75f, 2.0f)
    private val LOCALES = listOf("en", "ru", "en-XA")
    private val WIDTHS = listOf(320, 412)
  }
}
