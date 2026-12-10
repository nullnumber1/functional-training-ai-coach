package com.nullnumber1.aifit.core.ui.component.chart

/**
 * Spoken description of a chart: every finite value with its axis caption, for example "60 kg on
 * Nov 30, 65 kg on Dec 12". [valueLabel] supplies the unit; [pointPattern] formats one value with
 * its caption and comes from a string resource. Blank captions (missing weeks) are spoken as values
 * only.
 */
internal fun chartSpokenDescription(
  points: List<ChartPoint>,
  valueLabel: (Float) -> String,
  pointPattern: String,
): String =
  points
    .filter { it.value.isFinite() }
    .joinToString(", ") { point ->
      val value = valueLabel(point.value)
      if (point.label.isBlank()) value else pointPattern.format(value, point.label)
    }
