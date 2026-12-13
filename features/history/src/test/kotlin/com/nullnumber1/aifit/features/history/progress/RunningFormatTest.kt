package com.nullnumber1.aifit.features.history.progress

import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import java.util.Locale
import kotlin.test.assertEquals
import org.junit.Test

class RunningFormatTest {

  private val state =
    RunningProgressUi(listOf(ChartPoint("Dec", 12f)), listOf(ChartPoint("Dec", 332f)))

  @Test
  fun `pace is spelled out in minutes and seconds with no separators`() {
    assertEquals(
      "5 min 32 s per km",
      state.paceLabel(332f, "min", "s", "per km"),
    )
  }

  @Test
  fun `pace rounds to whole seconds and keeps zero minutes`() {
    assertEquals("0 min 50 s per km", state.paceLabel(49.6f, "min", "s", "per km"))
    assertEquals("6 min 0 s per km", state.paceLabel(360f, "min", "s", "per km"))
  }

  @Test
  fun `title distance joins the number and its unit`() {
    assertEquals("5\u00A0km", titleDistanceLabel(5f, "km", Locale.ENGLISH))
    assertEquals("5\u00A0км", titleDistanceLabel(5f, "км", Locale.ENGLISH))
    assertEquals("12.4\u00A0km", titleDistanceLabel(12.4f, "km", Locale.ENGLISH))
  }
}
