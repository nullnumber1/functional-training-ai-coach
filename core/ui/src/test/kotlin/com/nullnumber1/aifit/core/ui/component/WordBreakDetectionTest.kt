package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Detects a wrap inside a word from the same text layout the invariant guard reads. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WordBreakDetectionTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `a word wider than its column is detected but a whole-word wrap is not`() {
    lateinit var measurer: TextMeasurer
    lateinit var style: TextStyle
    compose.setContent {
      AppTheme {
        style = MaterialTheme.typography.labelMedium
        measurer = rememberTextMeasurer()
      }
    }
    val density = compose.density
    val text = "Физкультурно-оздоровительный комплекс Заречье"
    val narrow = with(density) { 40.dp.toPx() }.toInt()
    val wide = with(density) { 400.dp.toPx() }.toInt()
    val narrowLayout =
      measurer.measure(text, style, constraints = Constraints(maxWidth = narrow), density = density)
    val wideLayout =
      measurer.measure(text, style, constraints = Constraints(maxWidth = wide), density = density)
    assertTrue("a narrow column must break a word", narrowLayout.breaksWord())
    assertFalse("a full-width column keeps every word whole", wideLayout.breaksWord())
  }

  @Test
  fun `a compound name wraps after its hyphen instead of inside the second word`() {
    lateinit var measurer: TextMeasurer
    lateinit var style: TextStyle
    compose.setContent {
      AppTheme {
        style = MaterialTheme.typography.labelMedium
        measurer = rememberTextMeasurer()
      }
    }
    val density = compose.density
    val name = "Физкультурно-оздоровительный комплекс Заречье"
    val column = with(density) { 130.dp.toPx() }.toInt()
    val plain =
      measurer.measure(name, style, constraints = Constraints(maxWidth = column), density = density)
    val shown =
      measurer.measure(
        name.breakableAfterHyphens(),
        style,
        constraints = Constraints(maxWidth = column),
        density = density,
      )
    assertTrue("without the helper the platform splits the second word", plain.breaksWord())
    assertFalse("with the helper every word stays whole", shown.breaksWord())
  }

  @Test
  fun `only a hyphen between two letters becomes a break opportunity`() {
    assertEquals(
      "Физкультурно-\u200Bоздоровительный",
      "Физкультурно-оздоровительный".breakableAfterHyphens(),
    )
    assertEquals("10-12 reps", "10-12 reps".breakableAfterHyphens())
    assertEquals("Park - North", "Park - North".breakableAfterHyphens())
  }
}
