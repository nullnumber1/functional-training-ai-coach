package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.semantics.SemanticsPropertyKey

/**
 * Marks the ButtonGroup overflow indicator. While the indicator is not needed it is composed
 * without layout area, so its clickable node has no touch target to check.
 */
val ButtonGroupOverflowIndicator = SemanticsPropertyKey<Unit>("ButtonGroupOverflowIndicator")
