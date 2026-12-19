package com.nullnumber1.aifit.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasTestTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppPalette
import com.nullnumber1.aifit.core.ui.theme.paletteColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The widget is painted with the app's palette, not the launcher's dynamic colors: the root
 * background comes from the same scheme as `AppTheme`, and the primary action is present in the
 * cells the widget targets.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetThemeTest {
  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private val twoByTwo = DpSize(180.dp, 217.dp)
  private val fourByTwo = DpSize(360.dp, 217.dp)

  private fun state(inProgress: Boolean = false) =
    WidgetState.Next(
      workoutId = "theme-widget",
      title = "Morning strength",
      blockKinds = listOf(BlockKind.Warmup, BlockKind.Strength),
      inProgress = inProgress,
    )

  private fun assertThemedCell(cell: DpSize, inProgress: Boolean) {
    listOf(AppPalette.Classic, AppPalette.Ember).forEach { palette ->
      listOf(false, true).forEach { dark ->
        val theme = WidgetTheme(palette = palette, dark = dark)
        runGlanceAppWidgetUnitTest {
          setContext(context)
          setAppWidgetSize(cell)
          provideComposable { WidgetContent(state(inProgress), theme) }

          onNode(hasTestTag(ACTION_TAG))
            .assertHasStartActivityClickAction(openWorkoutIntent(context, "theme-widget"))
        }

        val rendered = renderInCell(context, state(inProgress), cell, theme)
        assertTrue(
          paletteColorScheme(palette, dark).surfaceContainerLowest.toArgb() in
            rendered.backgroundColors,
          "background for $palette, dark=$dark in $cell is missing: ${rendered.backgroundColors}",
        )
      }
    }
  }

  private fun Context.withNightMode(night: Boolean): Context {
    val configuration = Configuration(resources.configuration)
    configuration.uiMode =
      (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return createConfigurationContext(configuration)
  }

  @Test
  fun `system mode resolves a different background for day and night`() {
    val background = WidgetTheme().colorSchemes(context).background()
    val day = background.getColor(context.withNightMode(false)).toArgb()
    val night = background.getColor(context.withNightMode(true)).toArgb()

    assertEquals(
      paletteColorScheme(AppPalette.Classic, dark = false).surfaceContainerLowest.toArgb(),
      day,
    )
    assertEquals(
      paletteColorScheme(AppPalette.Classic, dark = true).surfaceContainerLowest.toArgb(),
      night,
    )
    assertNotEquals(day, night)
  }

  @Test
  fun `an explicit mode keeps one background in day and night`() {
    val background = WidgetTheme(dark = false).colorSchemes(context).background()
    val expected =
      paletteColorScheme(AppPalette.Classic, dark = false).surfaceContainerLowest.toArgb()

    assertEquals(expected, background.getColor(context.withNightMode(false)).toArgb())
    assertEquals(expected, background.getColor(context.withNightMode(true)).toArgb())
  }

  @Test
  @Config(qualifiers = "en", fontScale = 1f)
  fun `English two by two at scale one is themed and has the action`() {
    assertThemedCell(twoByTwo, inProgress = false)
  }

  @Test
  @Config(qualifiers = "en", fontScale = 2f)
  fun `English two by two at scale two is themed and has the action`() {
    assertThemedCell(twoByTwo, inProgress = true)
  }

  @Test
  @Config(qualifiers = "en", fontScale = 1f)
  fun `English four by two at scale one is themed and has the action`() {
    assertThemedCell(fourByTwo, inProgress = false)
  }

  @Test
  @Config(qualifiers = "en", fontScale = 2f)
  fun `English four by two at scale two is themed and has the action`() {
    assertThemedCell(fourByTwo, inProgress = true)
  }

  @Test
  @Config(qualifiers = "ru", fontScale = 1f)
  fun `Russian two by two at scale one is themed and has the action`() {
    assertThemedCell(twoByTwo, inProgress = false)
  }

  @Test
  @Config(qualifiers = "ru", fontScale = 2f)
  fun `Russian two by two at scale two is themed and has the action`() {
    assertThemedCell(twoByTwo, inProgress = true)
  }

  @Test
  @Config(qualifiers = "ru", fontScale = 1f)
  fun `Russian four by two at scale one is themed and has the action`() {
    assertThemedCell(fourByTwo, inProgress = false)
  }

  @Test
  @Config(qualifiers = "ru", fontScale = 2f)
  fun `Russian four by two at scale two is themed and has the action`() {
    assertThemedCell(fourByTwo, inProgress = true)
  }
}
