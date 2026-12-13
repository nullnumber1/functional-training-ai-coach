package com.nullnumber1.aifit

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Russian body, hint and error texts address the user, so they use the polite imperative rather
 * than an infinitive. Button labels, titles and content descriptions are out of scope.
 */
class RussianBodyCopyTest {
  @Test
  fun `body hint and error texts do not start with an infinitive`() {
    val violations =
      russianStrings()
        .filter { (_, key, text) ->
          isUserFacingText(key) && !isAllowed(key) && startsWithInfinitive(text)
        }
        .map { (file, key, text) -> "$key (${file.name}): $text" }

    val report = buildString {
      appendLine("Russian body/hint/error texts must use the polite imperative:")
      violations.forEach(::appendLine)
      appendLine("Allowed infinitives (button labels and content descriptions):")
      ALLOWED_INFINITIVES.forEach { (key, reason) -> appendLine("$key: $reason") }
    }
    assertTrue(report, violations.isEmpty())
  }

  @Test
  fun `allow-list contains only keys that still start with an infinitive`() {
    val byKey = russianStrings().associateBy { it.second }
    ALLOWED_INFINITIVES.keys.forEach { key ->
      val (file, _, text) =
        byKey[key] ?: error("Allow-listed key $key is missing from values-ru resources")
      assertTrue(
        "$key (${file.name}) no longer starts with an infinitive; remove it from the allow-list",
        startsWithInfinitive(text),
      )
    }
  }

  private fun isUserFacingText(key: String) =
    key.endsWith("_body") ||
      key.endsWith("_hint") ||
      key.endsWith("_error") ||
      key.contains("_error_")

  private fun isAllowed(key: String) = key in ALLOWED_INFINITIVES

  private fun startsWithInfinitive(text: String): Boolean {
    val first = text.split(WHITESPACE).firstOrNull()?.lowercase() ?: return false
    return INFINITIVE_SUFFIXES.any(first::endsWith)
  }

  private fun russianStrings(): List<Triple<File, String, String>> {
    val strings = mutableListOf<Triple<File, String, String>>()
    russianResourceFiles().forEach { file ->
      STRING_TAG.findAll(file.readText()).forEach { match ->
        val value = unescape(stripTags(match.groupValues[2])).trim()
        if (value.isNotEmpty()) strings += Triple(file, match.groupValues[1], value)
      }
    }
    return strings
  }

  private fun russianResourceFiles(): List<File> {
    val root = repositoryRoot()
    val modules = mutableListOf<File>()
    root.listFiles()?.filterTo(modules) { it.isDirectory }
    listOf("core", "features").forEach { group ->
      File(root, group).listFiles()?.filterTo(modules) { it.isDirectory }
    }
    val files = mutableListOf<File>()
    modules.forEach { module ->
      File(module, "src/main/res/values-ru").listFiles()?.filterTo(files) {
        it.isFile && it.extension == "xml"
      }
    }
    assertFalse("No values-ru resources found under $root", files.isEmpty())
    return files
  }

  private fun repositoryRoot(): File {
    var dir = File(".").absoluteFile
    while (true) {
      if (File(dir, "settings.gradle.kts").isFile) return dir
      dir = dir.parentFile ?: error("Cannot find the repository root from ${dir.absolutePath}")
    }
  }

  private fun stripTags(value: String) = TAG.replace(value, "")

  private fun unescape(value: String) =
    value
      .replace("&apos;", "'")
      .replace("&quot;", "\"")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&amp;", "&")
      .replace("&#160;", "\u00a0")

  private companion object {
    val WHITESPACE = Regex("\\s+")
    val STRING_TAG = Regex("""<string\s+name="([^"]+)"[^>]*>([\s\S]*?)</string>""")
    val TAG = Regex("""<[^>]+>""")
    val INFINITIVE_SUFFIXES = listOf("ться", "тись", "ть", "ти")

    /**
     * Keys whose infinitive is correct: they are action labels, not sentences addressed to the
     * user.
     */
    val ALLOWED_INFINITIVES =
      mapOf(
        "today_dismiss_error" to "Dismiss button label.",
        "preview_dismiss_confirm_error" to "Dismiss error button label.",
      )
  }
}
