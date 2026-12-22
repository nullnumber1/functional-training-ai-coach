package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.history.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #666: the Strength hint explains why one weighted workout is not enough. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class StrengthHintCopyAcceptanceTest {

  @Test
  fun `the English hint names two workouts`() {
    assertStrengthHintNamesTwoWorkouts(hint())
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the Russian hint names two workouts`() {
    assertStrengthHintNamesTwoWorkouts(hint())
  }

  private fun hint(): String =
    ApplicationProvider.getApplicationContext<Context>().getString(R.string.progress_strength_hint)
}
