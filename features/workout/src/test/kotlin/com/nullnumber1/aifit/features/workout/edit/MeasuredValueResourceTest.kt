package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MeasuredValueResourceTest {

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  fun `calories and distance take the number as a resource argument`() {
    assertEquals(
      "12 cal",
      context.resources.getQuantityString(R.plurals.workout_edit_calories_value, 12, 12),
    )
    assertEquals("40 m", context.getString(R.string.workout_edit_distance_value, 40))
  }
}
