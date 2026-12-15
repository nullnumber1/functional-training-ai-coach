package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.IslandContentInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Settings section titles sit on the same content edge as the islands below them. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class SettingsSectionHeaderAlignmentTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `first section title starts at the first island card edge`() {
    compose.setContent { AppTheme { Surface { SettingsScreen() } } }
    compose.waitForIdle()
    val title =
      compose
        .onNode(
          hasText(
            ApplicationProvider.getApplicationContext<Context>().getString(R.string.settings_coach),
          ),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
        .boundsInRoot
    val card =
      compose
        .onAllNodes(
          SemanticsMatcher("island row") { it.config.getOrNull(IslandContentInset) != null },
          useUnmergedTree = true,
        )[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "Section title starts at ${title.left} while the first card starts at ${card.left}",
      abs(title.left - card.left) <= tolerance,
    )
  }

  @Test
  fun `subtitle has no final period in either locale`() {
    listOf("values", "values-ru").forEach { locale ->
      val xml = File("src/main/res/$locale/strings.xml").readText()
      val subtitle =
        Regex("""<string name="settings_subtitle">(.*?)</string>""").find(xml)?.groupValues?.get(1)
          ?: error("No settings_subtitle in $locale")
      assertFalse("$locale subtitle ends with a period", subtitle.endsWith("."))
      assertFalse("$locale still declares settings_placeholder", "settings_placeholder" in xml)
    }
  }
}
