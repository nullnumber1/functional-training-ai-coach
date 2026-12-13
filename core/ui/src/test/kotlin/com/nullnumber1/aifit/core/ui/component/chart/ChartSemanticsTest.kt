package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ASPECT_RATIO_TEST = 16f / 9f

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChartSemanticsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `line chart is one semantics node`() {
    compose.setContent {
      AppTheme {
        Surface {
          LineChart(points = previewLinePoints(), contentDescription = "Weight progression")
        }
      }
    }

    compose.onNodeWithContentDescription("Weight progression").assertIsDisplayed()
  }

  @Test
  fun `bar chart is one semantics node`() {
    compose.setContent {
      AppTheme {
        Surface { WeeklyBarChart(bars = previewWeeklyPoints(), contentDescription = "Attendance") }
      }
    }

    compose.onNodeWithContentDescription("Attendance").assertIsDisplayed()
  }

  @Test
  fun `empty line chart draws nothing`() {
    compose.setContent { AppTheme { Surface { LineChart(emptyList(), "Empty line") } } }

    compose.onNodeWithContentDescription("Empty line").assertDoesNotExist()
  }

  @Test
  fun `empty bar chart draws nothing`() {
    compose.setContent { AppTheme { Surface { WeeklyBarChart(emptyList(), "Empty bars") } } }

    compose.onNodeWithContentDescription("Empty bars").assertDoesNotExist()
  }

  @Test
  fun `non-finite values are ignored without breaking composition`() {
    compose.setContent {
      AppTheme {
        Column {
          LineChart(
            points = listOf(ChartPoint("1", 1f), ChartPoint("2", Float.NaN), ChartPoint("3", 3f)),
            contentDescription = "Line with NaN",
          )
          WeeklyBarChart(
            bars =
              listOf(
                ChartPoint("1", 1f),
                ChartPoint("2", Float.POSITIVE_INFINITY),
                ChartPoint("3", 3f),
              ),
            contentDescription = "Bars with infinity",
          )
        }
      }
    }

    compose.onNodeWithContentDescription("Line with NaN").assertIsDisplayed()
    compose.onNodeWithContentDescription("Bars with infinity").assertIsDisplayed()
  }

  @Test
  fun `only non-finite values draw nothing`() {
    compose.setContent {
      AppTheme { LineChart(listOf(ChartPoint("1", Float.NaN)), "Only NaN") }
    }

    compose.onNodeWithContentDescription("Only NaN").assertDoesNotExist()
  }

  @Test
  fun `chart keeps the default aspect ratio`() {
    compose.setContent {
      AppTheme {
        Surface {
          LineChart(
            points = previewLinePoints(),
            contentDescription = "Weight progression",
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    val node = compose.onNodeWithContentDescription("Weight progression").fetchSemanticsNode()
    assertEquals(node.size.width / ASPECT_RATIO_TEST, node.size.height.toFloat(), 1f)
  }

  @Test
  fun `line chart speaks values with units and dates by default`() {
    compose.setContent {
      AppTheme {
        Surface {
          LineChart(
            points = listOf(ChartPoint("Nov 30", 60f), ChartPoint("Dec 12", 65f)),
            valueLabel = { "${formatChartValue(it, Locale.ENGLISH)} kg" },
          )
        }
      }
    }

    compose.onNodeWithContentDescription("60 kg on Nov 30, 65 kg on Dec 12").assertIsDisplayed()
  }

  @Test
  fun `bar chart speaks values with units and week captions by default`() {
    compose.setContent {
      AppTheme {
        Surface {
          WeeklyBarChart(
            bars = listOf(ChartPoint("1", 3f), ChartPoint("2", 4f)),
            valueLabel = { "${formatChartValue(it, Locale.ENGLISH)} min" },
          )
        }
      }
    }

    compose.onNodeWithContentDescription("3 min on 1, 4 min on 2").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian bar chart ties every count to its week in the spoken description`() {
    val spokenCount: (Float) -> String = { if (it == 2f) "2 тренировки" else "0 тренировок" }

    compose.setContent {
      AppTheme {
        Surface {
          WeeklyBarChart(
            bars = listOf(ChartPoint("7 дек.", 2f), ChartPoint("14 дек.", 0f)),
            valueLabel = spokenCount,
          )
        }
      }
    }

    compose
      .onNodeWithContentDescription("2 тренировки на 7 дек., 0 тренировок на 14 дек.")
      .assertIsDisplayed()
  }

  @Test
  fun `explicit screen description is still announced`() {
    compose.setContent {
      AppTheme {
        Surface {
          LineChart(
            points = listOf(ChartPoint("Nov 30", 60f)),
            contentDescription = "Latest top set: 60 kg",
            valueLabel = { "${formatChartValue(it, Locale.ENGLISH)} kg" },
          )
        }
      }
    }

    compose.onNodeWithContentDescription("Latest top set: 60 kg").assertIsDisplayed()
    compose.onNodeWithContentDescription("60 kg on Nov 30").assertDoesNotExist()
  }
}
