package com.nullnumber1.aifit.core.ai.client

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every AI request shares one output limit: the provider charges model reasoning and the final
 * answer against the same budget, so a per-request limit can cut off an answer.
 */
class OutputLimitGuardTest {

  @Test
  fun `core ai main declares one shared output token limit`() {
    val (root, sources) = mainSources()
    val declarations =
      Regex(
        """^\s*(?:(?:private|internal|public)\s+)?const val (\w+)\s*=\s*(\d+)""",
        RegexOption.MULTILINE,
      )
    val outputLimits =
      sources
        .flatMap { file ->
          declarations
            .findAll(file.readText())
            .map { "${file.relativeTo(root)}: ${it.value.trim()}" }
            .toList()
        }
        .filter { "OUTPUT" in it.substringAfter("const val ").substringBefore(" ") }

    assertEquals(
      listOf(
        "core/ai/src/main/kotlin/com/nullnumber1/aifit/core/ai/client/ChatClient.kt: " +
          "internal const val MAX_OUTPUT_TOKENS = 8192",
      ),
      outputLimits.sorted(),
    )
  }

  @Test
  fun `core ai main passes no other output limit`() {
    val (root, sources) = mainSources()
    val forbidden = Regex("""\bMAX_TOKENS\b|maxTokens\s*=\s*\d+""")
    val hits = sources.flatMap { file ->
      file.readText().lines().withIndex().flatMap { (index, line) ->
        forbidden.findAll(line).map { "${file.relativeTo(root)}:${index + 1}: $line" }.toList()
      }
    }

    assertTrue("Another output limit is present: $hits", hits.isEmpty())
  }
}

private fun mainSources(): Pair<File, List<File>> {
  val root =
    generateSequence(File(".").absoluteFile) { it.parentFile }
      .first { File(it, "settings.gradle.kts").isFile }
  val sources =
    File(root, "core/ai/src/main/kotlin")
      .walkTopDown()
      .filter { it.isFile && it.extension == "kt" }
      .toList()
  return root to sources
}
