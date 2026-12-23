package com.nullnumber1.aifit.core.ui.testing

import android.widget.Magnifier
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * Never opens the magnifier of a text selection. Robolectric gives its window no surface, so the
 * platform crashes when it closes the window after a double tap.
 */
@Implements(Magnifier::class)
class NoMagnifier {
  @Implementation
  fun show(
    sourceCenterX: Float,
    sourceCenterY: Float,
    magnifierCenterX: Float,
    magnifierCenterY: Float,
  ) = Unit
}
