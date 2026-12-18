package com.nullnumber1.aifit.core.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automatic hyphenation inserts hyphens into ordinary words and renders differently between the
 * layout engine used in tests and the one on the device. Only an explicit opt-out is allowed.
 */
class HyphenationGuardTest {
  @Test
  fun `features and core set no hyphenation mode other than None`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val forbidden = Regex("""Hyphens\.(?!None\b)""")
    val separator = "${File.separator}src${File.separator}"
    val hits =
      listOf("features", "core")
        .flatMap { module ->
          File(root, module).walkTopDown().filter { file ->
            file.isFile && file.extension == "kt" && file.path.contains(separator)
          }
        }
        .filterNot { it.name == "HyphenationGuardTest.kt" }
        .flatMap { file ->
          file.readText().lines().withIndex().flatMap { (index, line) ->
            forbidden.findAll(line).map { "${file.relativeTo(root)}:${index + 1}: $line" }.toList()
          }
        }
    assertTrue("Automatic hyphenation is forbidden: $hits", hits.isEmpty())
  }
}
