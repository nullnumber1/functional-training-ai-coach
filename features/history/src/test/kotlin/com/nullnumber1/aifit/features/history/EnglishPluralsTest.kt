package com.nullnumber1.aifit.features.history

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** English stat captions take the singular form for one and the plural form for other counts. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EnglishPluralsTest {

  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  @Test
  fun `workout stat unit uses singular for one and plural for two`() {
    assertEquals("workout", resources.getQuantityString(R.plurals.progress_stat_workouts, 1))
    assertEquals("workouts", resources.getQuantityString(R.plurals.progress_stat_workouts, 2))
  }

  @Test
  fun `active week stat unit uses singular for one and plural for two`() {
    assertEquals(
      "active week",
      resources.getQuantityString(R.plurals.progress_stat_active_weeks, 1),
    )
    assertEquals(
      "active weeks",
      resources.getQuantityString(R.plurals.progress_stat_active_weeks, 2),
    )
  }
}
