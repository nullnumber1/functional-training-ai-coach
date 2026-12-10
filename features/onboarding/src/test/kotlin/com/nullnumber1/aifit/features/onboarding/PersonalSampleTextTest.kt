package com.nullnumber1.aifit.features.onboarding

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Preview and test samples must not carry details of a real person's profile. */
class PersonalSampleTextTest {
  @get:Rule val temporaryFolder = TemporaryFolder()

  @Test
  fun `module sources contain no personal seed phrasing`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val hits = personalSampleTextHits(root)
    assertTrue("Personal seed phrasing must not appear in src: $hits", hits.isEmpty())
  }

  @Test
  fun `scan covers every source text extension`() {
    val root = temporaryFolder.newFolder("project")
    TEXT_EXTENSIONS.forEach { extension ->
      write(root, "module/src/main/sample_$extension.$extension", SAMPLE_PHRASE)
    }
    val hits = personalSampleTextHits(root)
    assertEquals("All scanned extensions must be checked", TEXT_EXTENSIONS.size, hits.size)
  }

  @Test
  fun `scan ignores generated files under build`() {
    val root = temporaryFolder.newFolder("project")
    write(root, "module/src/main/sample.json", SAMPLE_PHRASE)
    write(root, "module/build/generated/sample.json", SAMPLE_PHRASE)
    val hits = personalSampleTextHits(root)
    assertEquals("Only src files must be checked", 1, hits.size)
    assertTrue(hits.single().contains("src/main"))
  }

  @Test
  fun `scan ignores files outside src`() {
    val root = temporaryFolder.newFolder("project")
    write(root, "module/sample.json", SAMPLE_PHRASE)
    assertTrue(personalSampleTextHits(root).isEmpty())
  }

  private fun personalSampleTextHits(root: File): List<String> {
    val sourceMarker = "${File.separator}src${File.separator}"
    val buildMarker = "${File.separator}build${File.separator}"
    return root
      .walkTopDown()
      .filter { file ->
        file.isFile &&
          file.path.contains(sourceMarker) &&
          !file.path.contains(buildMarker) &&
          file.extension in TEXT_EXTENSIONS
      }
      .mapNotNull { file ->
        val text = file.readText()
        FORBIDDEN.firstOrNull { text.contains(it, ignoreCase = true) }
          ?.let { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
      }
      .toList()
      .sorted()
  }

  private fun write(root: File, path: String, text: String) {
    val file = File(root, path)
    file.parentFile?.mkdirs()
    file.writeText(text)
  }

  private companion object {
    val TEXT_EXTENSIONS = setOf("kt", "kts", "xml", "json", "txt", "md")
    // Assembled so the guard itself never contains the phrase it rejects.
    val FORBIDDEN = listOf("cross" + "fit athlete", "former " + "crossfit")
    val SAMPLE_PHRASE = FORBIDDEN.first()
  }
}
