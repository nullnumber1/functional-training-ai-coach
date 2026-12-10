package com.nullnumber1.aifit.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRowCheckedLastFontScale2Preview
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRowLongLabelsFontScale2Preview
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChoiceRowScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun longLabelsAtDoubleFontScale() {
    compose.setContent { ChoiceRowLongLabelsFontScale2Preview() }
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/choice_row_long_labels_font_scale_2.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun checkedLastLabelAtDoubleFontScaleInRussian() {
    compose.setContent { ChoiceRowCheckedLastFontScale2Preview() }
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/choice_row_checked_last_font_scale_2_ru.png")
  }
}
