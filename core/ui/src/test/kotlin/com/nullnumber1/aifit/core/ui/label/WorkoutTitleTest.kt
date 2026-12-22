package com.nullnumber1.aifit.core.ui.label

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Only a run session with the neutral stored title reads in the app language (#634). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class WorkoutTitleTest {
  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  @Test
  fun `a free run reads in Russian`() =
    assertEquals("Бег", workoutTitle(resources, FREE_RUN_TITLE, isRunSession = true))

  @Test
  @Config(qualifiers = "en")
  fun `a free run reads in English`() =
    assertEquals("Run", workoutTitle(resources, FREE_RUN_TITLE, isRunSession = true))

  @Test
  fun `a run from the coach keeps its title`() =
    assertEquals("Easy Run", workoutTitle(resources, "Easy Run", isRunSession = true))

  @Test
  fun `an ordinary workout with the title Run keeps it`() =
    assertEquals("Run", workoutTitle(resources, "Run", isRunSession = false))
}
