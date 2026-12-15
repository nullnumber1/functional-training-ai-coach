package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The seed row and its sheet name what the text is in plain words, not the glossary term. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsSeedTitleTest {

  @Test
  @Config(qualifiers = "en")
  fun `English row and sheet use plain wording`() {
    val row = context.getString(R.string.settings_seed)
    val sheet = context.getString(R.string.settings_sheet_seed_title)
    assertNotEquals("The row still uses the internal term", "Seed", row)
    assertNotEquals("The sheet still uses the internal term", "Seed", sheet)
    assertEquals("About you and your goals", row)
    assertEquals("About you and your goals", sheet)
  }

  @Test
  @Config(qualifiers = "ru")
  fun `Russian row and sheet use plain wording`() {
    val row = context.getString(R.string.settings_seed)
    val sheet = context.getString(R.string.settings_sheet_seed_title)
    assertNotEquals("The row still uses the internal term", "Сид", row)
    assertNotEquals("The sheet still uses the internal term", "Сид", sheet)
    assertEquals("О себе и целях", row)
    assertEquals("О себе и целях", sheet)
  }

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()
}
