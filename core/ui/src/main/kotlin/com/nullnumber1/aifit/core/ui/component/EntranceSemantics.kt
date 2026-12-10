package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.semantics.SemanticsPropertyKey

/** Test seam: exposes the animated entrance values without reaching for a screenshot. */
object EntranceSemantics {
  val Alpha = SemanticsPropertyKey<Float>("EntranceAlpha")
  val TranslationY = SemanticsPropertyKey<Float>("EntranceTranslationY")
}
