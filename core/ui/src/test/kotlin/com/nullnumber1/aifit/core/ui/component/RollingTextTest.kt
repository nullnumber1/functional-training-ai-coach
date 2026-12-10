package com.nullnumber1.aifit.core.ui.component

import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeProviderCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RollingTextTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `a changed digit settles to the new text on the virtual clock`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.mainClock.autoAdvance = false
    var text by mutableStateOf("45")
    compose.setContent {
      AppTheme { RollingText(text, AppTheme.numerals.timerRing, Modifier.testTag(TAG)) }
    }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()

    text = "44"
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(1000)
    compose.waitForIdle()

    assertEquals("44", mergedText())
  }

  @Test
  fun `numbers are drawn with tabular figures`() {
    var layout: TextLayoutResult? = null
    compose.setContent {
      AppTheme {
        RollingTextWithLayout(
          "45",
          AppTheme.numerals.timerRing.copy(fontFeatureSettings = null),
          Modifier,
          onLayout = { layout = it },
        )
      }
    }
    assertEquals("tnum", checkNotNull(layout).layoutInput.style.fontFeatureSettings)
  }

  @Test
  fun `accessibility services receive one whole value instead of digits`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    compose.setContent {
      AppTheme { RollingText("42", AppTheme.numerals.timerRing, Modifier.testTag(TAG)) }
    }
    val node = compose.onNodeWithTag(TAG, useUnmergedTree = true).fetchSemanticsNode()
    val provider = accessibilityProvider()

    val whole = checkNotNull(provider.createAccessibilityNodeInfo(node.id)).text?.toString()
    assertEquals("42", whole)
    val childTexts =
      node.children.mapNotNull { child ->
        provider.createAccessibilityNodeInfo(child.id)?.text?.toString()
      }
    assertFalse("4" in childTexts || "2" in childTexts)
  }

  @Test
  fun `onNodeWithText finds exactly one whole value node`() {
    compose.setContent { AppTheme { RollingText("42", AppTheme.numerals.timerRing) } }

    compose.onAllNodesWithText("42").assertCountEquals(1)
  }

  @Test
  fun `a caller content description survives the whole value semantics`() {
    compose.setContent {
      AppTheme {
        RollingText(
          "42",
          AppTheme.numerals.timerRing,
          Modifier.testTag(TAG).semantics { contentDescription = DESCRIPTION },
        )
      }
    }

    val node = compose.onNodeWithTag(TAG).fetchSemanticsNode()
    assertEquals("42", node.config[SemanticsProperties.Text].joinToString("") { it.text })
    assertEquals(DESCRIPTION, node.config[SemanticsProperties.ContentDescription].single())
  }

  private fun mergedText(): String =
    compose.onNodeWithTag(TAG).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(
      "",
    ) {
      it.text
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
    const val TAG = "rolling text"
    const val DESCRIPTION = "Weight"
    const val COMPOSE_VIEW_CLASS = "androidx.compose.ui.platform.AndroidComposeView"
  }
}
