package com.nullnumber1.aifit.features.onboarding

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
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
    EXPECTED_EXTENSIONS.forEach { extension ->
      write(root, "module/src/main/sample_$extension.$extension", SAMPLE_PHRASE)
    }
    val hits = personalSampleTextHits(root)
    assertEquals("Every source text extension must be scanned", EXPECTED_EXTENSIONS.size, hits.size)
    EXPECTED_EXTENSIONS.forEach { extension ->
      val path = "module/src/main/sample_$extension.$extension"
      assertTrue(
        "Extension $extension must be scanned: $hits",
        hits.any { it.startsWith("$path: ") },
      )
    }
  }

  @Test
  fun `scan uses relative path when checkout is under build directory`() {
    val root = temporaryFolder.newFolder("build", "project")
    val buildMarker = "${File.separator}build${File.separator}"
    assertTrue(
      "Test setup must place the project under a build directory",
      root.absolutePath.contains(buildMarker),
    )
    write(root, "module/src/main/sample.json", SAMPLE_PHRASE)
    val hits = personalSampleTextHits(root)
    assertEquals("Relative paths must decide src and build membership: $hits", 1, hits.size)
    assertTrue(hits.single().startsWith("module/src/main/sample.json: "))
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
    write(root, "module/src/main/clean.json", "benign sample")
    write(root, "module/sample.json", SAMPLE_PHRASE)
    assertTrue(personalSampleTextHits(root).isEmpty())
  }

  @Test
  fun `empty scan fails the guard`() {
    val root = temporaryFolder.newFolder("project")
    val error = assertThrows(IllegalStateException::class.java) { personalSampleTextHits(root) }
    assertTrue(
      "Empty scan must fail: ${error.message}",
      error.message.orEmpty().contains("No source files"),
    )
  }

  // Membership in src and build is decided on the path relative to the scan root: an absolute
  // prefix such as a checkout under a directory named build must not hide every source file.
  private fun personalSampleTextHits(root: File): List<String> {
    val sourceMarker = "${File.separator}src${File.separator}"
    val buildMarker = "${File.separator}build${File.separator}"
    val files =
      root
        .walkTopDown()
        .filter { file ->
          val relativePath = file.relativeTo(root).path
          file.isFile &&
            relativePath.contains(sourceMarker) &&
            !relativePath.contains(buildMarker) &&
            file.extension in TEXT_EXTENSIONS
        }
        .toList()
    check(files.isNotEmpty()) { "No source files were scanned under ${root.absolutePath}" }
    return files
      .mapNotNull { file ->
        val text = file.readText()
        FORBIDDEN.firstOrNull { text.contains(it, ignoreCase = true) }
          ?.let { "${file.relativeTo(root).invariantSeparatorsPath}: $it" }
      }
      .sorted()
  }

  private fun write(root: File, path: String, text: String) {
    val file = File(root, path)
    file.parentFile?.mkdirs()
    file.writeText(text)
  }

  private companion object {
    val TEXT_EXTENSIONS = setOf("kt", "kts", "xml", "json", "txt", "md")
    // Kept separate from the scanned set: dropping an extension from that set must fail the test.
    val EXPECTED_EXTENSIONS = listOf("kt", "kts", "xml", "json", "txt", "md")
    // Assembled so the guard itself never contains the phrase it rejects.
    val FORBIDDEN = listOf("cross" + "fit athlete", "former " + "crossfit")
    val SAMPLE_PHRASE = FORBIDDEN.first()
  }
}
