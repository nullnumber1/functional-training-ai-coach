package com.nullnumber1.aifit.features.settings.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.testing.LayoutMatrix
import com.nullnumber1.aifit.core.ui.testing.assertCenteredIconLabel
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** The map picker keeps its layout, and the icon of Set location next to its wrapped label. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MapEditorLayoutInvariantsTest(
  fontScale: Float,
  localeTag: String,
  widthDp: Int,
) {
  private val matrix = LayoutMatrix(fontScale, localeTag, widthDp)

  @get:Rule val compose = createComposeRule()

  private var open by mutableStateOf(true)

  @Test
  fun layoutHoldsAfterBackAndReturn() {
    compose.setContent {
      matrix.Content {
        AppTheme {
          Surface(Modifier.fillMaxSize()) {
            if (open) {
              MapEditor(
                camera = MapCamera(GeoPoint(52.52, 13.41), MapDefaults.STREET_ZOOM),
                dark = false,
                palette = mapPalette(MaterialTheme.colorScheme),
                onCancel = {},
                onSet = {},
                onCameraMoved = {},
                factory = FakeMapHostFactory(MapLoadState.Content),
              )
            } else {
              Text("Places")
            }
          }
        }
      }
    }
    assertLayout()

    open = false
    compose.waitForIdle()
    compose.onNodeWithTag(MapEditorTags.SET).assertDoesNotExist()
    open = true
    assertLayout()
  }

  private fun assertLayout() {
    compose.waitForIdle()
    compose.assertCenteredIconLabel(compose.onNodeWithTag(MapEditorTags.SET))
    compose.assertLayoutInvariants(compose.onRoot())
  }

  companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "font={0} locale={1} width={2}")
    fun configurations(): List<Array<Any>> =
      listOf(1f, 2f).flatMap { scale ->
        listOf("en", "ru").flatMap { locale ->
          listOf(360, 411).map { width -> arrayOf<Any>(scale, locale, width) }
        }
      }
  }
}
