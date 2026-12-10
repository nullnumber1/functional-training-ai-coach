package com.nullnumber1.aifit.core.ui.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Reduced motion and standalone-screen fallbacks of the shared title modifier. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SharedTransitionsTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `both sides of a pair derive the same key from the workout id`() {
    assertEquals("history-title-dec-28", historyTitleKey("dec-28"))
    assertNotEquals(historyTitleKey("dec-28"), historyTitleKey("dec-29"))
  }

  @Test
  fun `both sides of a catalog pair derive the same key from the exercise id`() {
    assertEquals("exercise-title:back_squat", exerciseTitleKey("back_squat"))
    assertNotEquals(exerciseTitleKey("back_squat"), exerciseTitleKey("goblet_squat"))
  }

  @Test
  fun `both sides of a workout pair derive the same key from the workout id`() {
    assertEquals("workout-title:dec-28", workoutTitleKey("dec-28"))
    assertNotEquals(workoutTitleKey("dec-28"), workoutTitleKey("dec-29"))
  }

  @Test
  fun `zero animation scale never enables shared bounds`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    var shared = 0
    compose.setContent {
      SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
          Box(Modifier.sharedTitleWithObserver(historyTitleKey("dec-28")) { shared++ }.testTag(TAG))
        }
      }
    }
    compose.waitForIdle()

    // There is no NavDisplay here: reading LocalNavAnimatedContentScope would throw.
    assertEquals(0, shared)
    compose.onNodeWithTag(TAG).assertExists()
  }

  @Test
  fun `a standalone screen without the navigation scope renders untouched`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    var shared = 0
    compose.setContent {
      Box(Modifier.sharedTitleWithObserver(historyTitleKey("dec-28")) { shared++ }.testTag(TAG))
    }
    compose.waitForIdle()

    assertEquals(0, shared)
    compose.onNodeWithTag(TAG).assertExists()
  }

  private companion object {
    const val TAG = "shared title"
  }
}
