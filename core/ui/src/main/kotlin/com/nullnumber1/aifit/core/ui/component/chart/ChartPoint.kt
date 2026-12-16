package com.nullnumber1.aifit.core.ui.component.chart

/**
 * One labeled value of a chart. Points and bars are placed evenly along the X axis in list order;
 * [label] is a short axis caption supplied by the screen. [compactLabel] is the shorter form that
 * keeps the month, supplied from the same date formatter; a caption without it is dropped when it
 * cannot be anchored to its own slot.
 */
data class ChartPoint(val label: String, val value: Float, val compactLabel: String? = null)
