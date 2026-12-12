package com.nullnumber1.aifit.features.settings

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The old gym equipment sheet was replaced by per-place inventories; keep its symbols out. */
class SettingsDeadCodeGuardTest {
  @Test
  fun `the removed equipment sheet has no references`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val source = File(root, "features/settings/src")
    val symbols =
      listOf(
        "Equipment" + "Sheet",
        "onEdit" + "Equipment",
        "settings_sheet_equipment" + "_title",
      )
    val hits =
      source
        .walkTopDown()
        .filter { it.isFile && it.extension in setOf("kt", "xml") }
        .filterNot { it.name == "SettingsDeadCodeGuardTest.kt" }
        .flatMap { file ->
          val text = file.readText()
          symbols.filter(text::contains).map { "${file.relativeTo(root)}: $it" }
        }
        .toList()
    assertTrue("Removed equipment sheet is still referenced: $hits", hits.isEmpty())
  }
}
