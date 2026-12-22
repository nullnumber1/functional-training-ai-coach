package com.nullnumber1.aifit.features.settings.acceptance

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.map.FakeMapHostFactory
import com.nullnumber1.aifit.features.settings.map.MapCamera
import com.nullnumber1.aifit.features.settings.map.MapDefaults
import com.nullnumber1.aifit.features.settings.map.MapEditor
import com.nullnumber1.aifit.features.settings.map.MapEditorTags
import com.nullnumber1.aifit.features.settings.map.mapPalette
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val MAP_LABEL_RU = "Задать местоположение"
private const val MAP_LEFT = "Synthetic settings"

/** Acceptance tests of #714: the icon of Set location stays next to its label. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapPickerIconAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val factory = FakeMapHostFactory()
  private var window by mutableStateOf(LayoutMatrix(1f, "en", PHONE))
  private var open by mutableStateOf(true)
  private var saved = 0

  @Test
  fun `the gap to the widest line is 8 to 12 dp in every window`() = forEveryWindow {
    group().assertGap("$window")
  }

  @Test
  fun `the icon and the label are centered as one group in every window`() = forEveryWindow {
    group().assertCentered("$window")
  }

  @Test
  fun `the icon is on the first line in every window`() = forEveryWindow {
    group().assertIconOnFirstLine("$window")
  }

  @Test
  fun `a label of one line keeps its icon`() {
    show()

    val group = group()
    assertEquals(1, group.lineCount, "setup: the label has one line")
    group.assertAll("$window")
  }

  @Test
  fun `the group holds when the label wraps and unwraps on the screen`() {
    show()

    listOf(2f to "ru", 1f to "en", 2f to "ru").forEach { (fontScale, locale) ->
      change(LayoutMatrix(fontScale, locale, NARROW))
      val group = group()
      assertEquals(fontScale > 1f, group.lineCount > 1, "setup: the lines in $window")
      group.assertAll("$window")
    }
  }

  @Test
  fun `the icon is next to the label after Back and a new opening`() {
    show()
    change(LayoutMatrix(2f, "ru", NARROW))

    compose.onNodeWithTag(MapEditorTags.CANCEL).performClick()
    compose.waitForIdle()
    compose.onNodeWithText(MAP_LEFT).assertIsDisplayed()
    compose.runOnIdle { open = true }

    group().assertAll("$window")
  }

  @Test
  fun `the picker keeps the layout invariants in every window`() = forEveryWindow {
    compose.assertLayoutInvariants(compose.onRoot())
  }

  @Test
  fun `a screen reader announces the button once`() {
    show()
    change(LayoutMatrix(2f, "ru", NARROW))

    val button = compose.onNodeWithTag(MapEditorTags.SET)
    val config = button.fetchSemanticsNode().config
    assertEquals(Role.Button, config[SemanticsProperties.Role])
    assertEquals(listOf(MAP_LABEL_RU), config[SemanticsProperties.Text].map { it.text })
    assertNull(config.getOrNull(SemanticsProperties.ContentDescription))

    button.performClick()

    assertEquals(1, saved)
  }

  private fun group(): IconLabelGroup =
    compose.iconLabelGroup(MapEditorTags.SET, MapEditorTags.SET_ICON)

  private fun forEveryWindow(check: () -> Unit) {
    show()
    var wrapped = 0
    for (locale in listOf("en", "ru")) {
      for (fontScale in listOf(1f, 2f)) {
        for (width in listOf(PHONE, NARROW)) {
          change(LayoutMatrix(fontScale, locale, width))
          if (group().lineCount > 1) wrapped++
          check()
        }
      }
    }
    assertTrue(wrapped > 0, "setup: no label wraps")
  }

  private fun change(next: LayoutMatrix) {
    compose.runOnIdle { window = next }
    compose.waitForIdle()
  }

  private fun show() {
    compose.setContent {
      window.Content {
        AppTheme {
          Surface {
            if (open) {
              MapEditor(
                camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
                dark = false,
                palette = mapPalette(MaterialTheme.colorScheme),
                onCancel = { open = false },
                onSet = { saved++ },
                onCameraMoved = {},
                factory = factory,
              )
            } else {
              Text(MAP_LEFT)
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    const val PHONE = 411
    const val NARROW = 360
  }
}
