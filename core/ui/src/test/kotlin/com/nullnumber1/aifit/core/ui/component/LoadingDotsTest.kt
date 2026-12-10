package com.nullnumber1.aifit.core.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** System reduced motion and accessibility behaviour of the dots row. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LoadingDotsTest {

  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `system animation scale zero keeps the dots still`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    render()

    val before = captureDots()
    compose.mainClock.advanceTimeBy(300)
    val after = captureDots()

    assertEquals(0f, animatorDurationScale(resolver))
    assertTrue("dots moved with animation off", before.sameAs(after))
  }

  @Test
  fun `dots move while animation is enabled`() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    render()

    val before = captureDots()
    compose.mainClock.advanceTimeBy(300)
    val after = captureDots()

    assertFalse("dots never moved", before.sameAs(after))
  }

  @Test
  fun `dots are not announced separately to accessibility`() {
    render()

    val dots = compose.onNodeWithTag(LoadingDotsTags.ROOT).onChildren().fetchSemanticsNodes()
    assertEquals(LoadingDotsMotion.DOT_COUNT, dots.size)
    assertTrue(dots.none { it.config.contains(SemanticsProperties.Text) })
    assertTrue(dots.none { it.config.contains(SemanticsProperties.ContentDescription) })
  }

  private fun render() {
    // The frame clock has to be manual before composition, otherwise infinite animations never
    // receive a frame in this test rule.
    compose.mainClock.autoAdvance = false
    compose.setContent { AppTheme { LoadingDots() } }
    compose.waitForIdle()
    compose.mainClock.advanceTimeByFrame()
  }

  private fun captureDots(): Bitmap =
    compose.onNodeWithTag(LoadingDotsTags.ROOT).captureToImage().asAndroidBitmap()
}
