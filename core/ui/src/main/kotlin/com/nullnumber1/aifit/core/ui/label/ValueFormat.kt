package com.nullnumber1.aifit.core.ui.label

/** English word order for synthetic data and tests; shipped UI passes a pattern from resources. */
const val DEFAULT_VALUE_PATTERN = "%1${'$'}s %2${'$'}s"

/** Number and unit from a string resource, so translation controls their order. */
fun formatValueWithUnit(pattern: String, value: String, unit: String): String =
  pattern.format(value, unit)
