package com.nullnumber1.aifit.features.history.progress

import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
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
}
