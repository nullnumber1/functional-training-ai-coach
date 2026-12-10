package com.nullnumber1.aifit.features.onboarding

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class RussianPluralsTest {

  @Test
  fun `Russian frequency option uses all four quantity forms`() {
    val expected =
      mapOf(
        1 to "1 раз",
        2 to "2 раза",
        5 to "5 раз",
        11 to "11 раз",
        21 to "21 раз",
      )
    expected.forEach { (count, text) ->
      assertEquals(text, quantity(R.plurals.onboarding_frequency_option, count))
    }
  }

  private fun quantity(id: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(id, count, count)
}
