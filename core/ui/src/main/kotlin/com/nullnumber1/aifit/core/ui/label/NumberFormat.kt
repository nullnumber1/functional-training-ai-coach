package com.nullnumber1.aifit.core.ui.label

import java.math.BigDecimal

/**
 * A dose number without trailing zeros and with a dot as the decimal separator, independent of the
 * device locale: 60.0 -> "60", 62.5 -> "62.5".
 */
fun formatNumber(value: Double): String =
  BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
