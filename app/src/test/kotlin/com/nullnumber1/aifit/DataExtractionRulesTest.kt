package com.nullnumber1.aifit

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.settings.AI_KEY_FILE
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataExtractionRulesTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `both sections back up database and DataStore but never the AI key`() {
    val sections = sections()

    assertEquals(setOf("cloud-backup", "device-transfer"), sections.keys)
    for ((name, includes) in sections) {
      assertTrue(
        includes.any { it.domain == "database" && it.path == "." },
        "$name must include the database",
      )
      assertTrue(
        includes.any { it.domain == "file" && it.path == "datastore/" },
        "$name must include DataStore files",
      )
      assertTrue(
        includes.none { it.domain == "no_backup" },
        "$name must not include no_backup: that directory is excluded by Android",
      )
      assertTrue(
        includes.none { AI_KEY_FILE in it.path },
        "$name must not include the AI key file",
      )
    }
  }

  private data class Include(val domain: String, val path: String)

  private fun sections(): Map<String, List<Include>> {
    val parser = context.resources.getXml(R.xml.data_extraction_rules)
    val result = LinkedHashMap<String, MutableList<Include>>()
    var current: String? = null
    try {
      while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        when (parser.eventType) {
          XmlPullParser.START_TAG ->
            when (parser.name) {
              "cloud-backup",
              "device-transfer" -> {
                current = parser.name
                result[current!!] = mutableListOf()
              }
              "include" -> {
                val section = checkNotNull(current) { "include outside a backup section" }
                result[section]!!.add(
                  Include(
                    checkNotNull(parser.getAttributeValue(null, "domain")),
                    checkNotNull(parser.getAttributeValue(null, "path")),
                  ),
                )
              }
            }
          XmlPullParser.END_TAG ->
            if (parser.name == current) {
              current = null
            }
        }
        parser.next()
      }
    } finally {
      parser.close()
    }
    return result
  }
}
