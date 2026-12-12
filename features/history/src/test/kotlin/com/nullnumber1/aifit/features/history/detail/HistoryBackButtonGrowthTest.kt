package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.LONG_EN_ERROR
import com.nullnumber1.aifit.features.history.R
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The full-width back action grows with its label and keeps a token gap to every edge. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryBackButtonGrowthTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `back button grows with font scale and keeps glyphs inside`() {
    val scale = mutableStateOf(1f)
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = scale.value)) {
        AppTheme { HistoryDetailScreen(HistoryDetailUiState.Error(LONG_EN_ERROR), {}) }
      }
    }
    val back = label(R.string.history_detail_back)
    val heights = mutableListOf<Float>()
    listOf(1f, 1.3f, 2f).forEach { value ->
      scale.value = value
      compose.waitForIdle()
      val button =
        compose
          .onNode(
            hasText(back) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button),
          )
          .fetchSemanticsNode()
          .boundsInRoot
      val icon =
        compose
          .onNodeWithTag(DETAIL_BACK_ICON_TAG, useUnmergedTree = true)
          .fetchSemanticsNode()
          .boundsInRoot
      val caption =
        compose.onNodeWithText(back, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertGlyphInside(button, icon, "icon", value)
      assertGlyphInside(button, caption, "label", value)
      heights += button.height
    }
    assertTrue(
      heights[1] > heights[0] && heights[2] > heights[1],
      "back button does not grow with font scale: $heights",
    )
  }

  private fun assertGlyphInside(button: Rect, glyph: Rect, name: String, fontScale: Float) {
    val gap = with(compose.density) { AppTheme.spacing.xs.toPx() }
    assertTrue(
      glyph.left - button.left >= gap - 1f &&
        button.right - glyph.right >= gap - 1f &&
        glyph.top - button.top >= gap - 1f &&
        button.bottom - glyph.bottom >= gap - 1f,
      "$name keeps no token gap to the back button at font $fontScale: $glyph in $button",
    )
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
