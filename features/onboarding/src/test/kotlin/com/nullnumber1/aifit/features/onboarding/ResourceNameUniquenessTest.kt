package com.nullnumber1.aifit.features.onboarding

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android merges resources by name across the whole APK, so a name must belong to one module. */
class ResourceNameUniquenessTest {
  @Test
  fun `resource names belong to a single module`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val owners = mutableMapOf<String, MutableSet<String>>()
    val marker = "${File.separator}src${File.separator}main${File.separator}res${File.separator}"
    root
      .walkTopDown()
      .filter { it.isDirectory && it.name.startsWith("values") && it.path.contains(marker) }
      .forEach { values ->
        val module = values.path.substringBefore(marker).substringAfterLast(File.separator)
        values
          .listFiles { it.extension == "xml" }
          ?.forEach { file ->
            DECLARATION.findAll(file.readText()).forEach { match ->
              owners.getOrPut(match.groupValues[1]) { mutableSetOf() }.add(module)
            }
          }
      }
    val collisions =
      owners
        .filterValues { it.size > 1 }
        .toSortedMap()
        .map { (name, modules) ->
          "$name -> ${modules.sorted()}"
        }
    assertTrue("Resource names must be unique across modules: $collisions", collisions.isEmpty())
  }

  private companion object {
    val DECLARATION =
      Regex(
        """<(?:string|plurals|string-array|array|color|dimen|style|bool|integer)\s+name="([^"]+)""",
      )
  }
}
