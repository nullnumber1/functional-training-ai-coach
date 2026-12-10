package com.nullnumber1.aifit.core.ui.component

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AssetImageScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun missingAssetKeepsItsPlaceholder() {
    compose.setContent {
      AppTheme {
        Surface {
          AssetImage(
            path = "missing.png",
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(AppTheme.sizes.emptyStateIcon * 2),
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/asset_image_missing.png")
  }

  @Test
  fun `missing asset path returns no bitmap instead of throwing`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertNull(loadAssetBitmap(context, "missing.png"))
  }
}
