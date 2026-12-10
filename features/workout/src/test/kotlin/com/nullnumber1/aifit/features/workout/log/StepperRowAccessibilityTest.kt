package com.nullnumber1.aifit.features.workout.log

import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeProviderCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class StepperRowAccessibilityTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `stepper value is announced to accessibility as one number`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.setContent { AppTheme { StepperRow("Reps", "11", {}, {}) } }

    val valueNode = compose.onAllNodesWithText("11").fetchSemanticsNodes().single()
    val provider = accessibilityProvider()

    assertEquals(
      "11",
      checkNotNull(provider.createAccessibilityNodeInfo(valueNode.id)).text?.toString(),
    )
  }

  private fun accessibilityProvider(): AccessibilityNodeProviderCompat {
    val view = composeView()
    val delegate = checkNotNull(ViewCompat.getAccessibilityDelegate(view))
    return checkNotNull(delegate.getAccessibilityNodeProvider(view))
  }

  private fun composeView(): View {
    val pending = ArrayDeque<View>()
    pending.add(checkNotNull(compose.activity.findViewById<View>(android.R.id.content)))
    while (pending.isNotEmpty()) {
      val view = pending.removeFirst()
      if (view.javaClass.name == COMPOSE_VIEW_CLASS) return view
      if (view is ViewGroup) {
        for (index in 0 until view.childCount) pending.add(view.getChildAt(index))
      }
    }
    error("AndroidComposeView not found")
  }

  private companion object {
    const val COMPOSE_VIEW_CLASS = "androidx.compose.ui.platform.AndroidComposeView"
  }
}
