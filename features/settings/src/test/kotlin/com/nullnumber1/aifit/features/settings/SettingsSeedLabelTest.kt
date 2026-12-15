package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The seed field label tells what to type instead of repeating the section and sheet title. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsSeedLabelTest {

  @Test
  @Config(qualifiers = "en")
  fun `English field label states what to type`() {
    assertLabelIsNotSheetTitle("Goals, experience, limitations")
  }

  @Test
  @Config(qualifiers = "ru")
  fun `Russian field label states what to type`() {
    assertLabelIsNotSheetTitle("Цели, опыт, ограничения")
  }

  private fun assertLabelIsNotSheetTitle(expected: String) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val label = context.getString(R.string.settings_sheet_seed_label)
    val sheetTitle = context.getString(R.string.settings_sheet_seed_title)
    assertEquals(expected, label)
    assertNotEquals("The field label repeats the sheet title", sheetTitle, label)
  }
}
