package com.nullnumber1.aifit.features.onboarding

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Preview and test samples must not carry details of a real person's profile. */
class PersonalSampleTextTest {
  @Test
  fun `module sources contain no personal seed phrasing`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val marker = "${File.separator}src${File.separator}"
    val hits =
      root
        .walkTopDown()
        .filter { it.isFile && it.path.contains(marker) && it.extension in TEXT_EXTENSIONS }
        .mapNotNull { file ->
          val text = file.readText()
          FORBIDDEN.firstOrNull { text.contains(it, ignoreCase = true) }
            ?.let { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
        }
        .toList()
        .sorted()
    assertTrue("Personal seed phrasing must not appear in src: $hits", hits.isEmpty())
  }

  private companion object {
    val TEXT_EXTENSIONS = setOf("kt", "xml")
    // Assembled so the guard itself never contains the phrase it rejects.
    val FORBIDDEN = listOf("cross" + "fit athlete", "former " + "crossfit")
  }
}
