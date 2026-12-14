package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One golden for the review editor sheet; the review table goldens cover the edited row itself. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewEditorScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun setEditorSheet() {
    compose.setContent {
      AppTheme {
        Surface {
          ReviewEditorSheet(
            row =
              ReviewRow(
                key = "s:0:0:0",
                title = ReviewTitle.Text("Back squat"),
                plan = ReviewValues(),
                actual = ReviewValues(kg = 62.5, reps = 6),
              ),
            onSave = {},
            onDismiss = {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/summary_debrief_editor.png")
  }
}
