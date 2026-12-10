package com.nullnumber1.aifit.features.history.detail

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Test

class DoseValueColorsTest {

  @Test
  fun `the previous value recedes into the island row and the new one stands out`() {
    listOf(lightColorScheme(), darkColorScheme()).forEach { scheme ->
      val was = scheme.doseValueColors(muted = true)
      val now = scheme.doseValueColors(muted = false)

      // The island row is surfaceContainer (IslandGroup), so the old value has no chip of its own.
      assertEquals(scheme.surfaceContainer, was.container)
      assertEquals(scheme.onSurfaceVariant, was.content)
      assertEquals(scheme.onSurface, now.content)
      assertNotEquals(was.container, now.container)
      assertNotEquals(was.content, now.content)
    }
  }
}
