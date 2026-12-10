package com.nullnumber1.aifit.core.ui.component.chart

/**
 * One labeled value of a chart. Points and bars are placed evenly along the X axis in list order;
 * [label] is a short axis caption supplied by the screen.
 */
data class ChartPoint(val label: String, val value: Float)
