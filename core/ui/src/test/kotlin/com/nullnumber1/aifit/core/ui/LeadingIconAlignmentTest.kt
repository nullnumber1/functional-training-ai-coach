package com.nullnumber1.aifit.core.ui

import com.nullnumber1.aifit.core.ui.component.shouldTopAlignLeadingIcon
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The shared three-line rule keeps short block headings centered. */
class LeadingIconAlignmentTest {

  @Test
  fun `two line content stays centered`() {
    assertFalse(shouldTopAlignLeadingIcon(kindLines = 1, formatLines = 1))
  }

  @Test
  fun `three lines top align the icon`() {
    assertTrue(shouldTopAlignLeadingIcon(kindLines = 2, formatLines = 1))
    assertTrue(shouldTopAlignLeadingIcon(kindLines = 1, formatLines = 2))
    assertTrue(shouldTopAlignLeadingIcon(kindLines = 1, formatLines = 1, extraLines = 1))
  }
}
