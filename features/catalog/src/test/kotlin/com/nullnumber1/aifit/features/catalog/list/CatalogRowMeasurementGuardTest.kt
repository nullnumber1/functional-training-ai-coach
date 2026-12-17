package com.nullnumber1.aifit.features.catalog.list

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** A catalog exercise row measures its width once and passes it down to the adaptive island row. */
class CatalogRowMeasurementGuardTest {
  @Test
  fun `exercise row measures once and passes the width down`() {
    val root =
      generateSequence(File(".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }
    val source =
      File(
          root,
          "features/catalog/src/main/kotlin/com/nullnumber1/aifit/features/catalog/list/CatalogContent.kt",
        )
        .readText()
    val row =
      source.substringAfter("private fun ExerciseRow(").substringBefore("\nprivate fun rowColor(")

    assertTrue(
      Regex("BoxWithConstraints").findAll(row).count() == 1,
      "ExerciseRow must measure its width in a single BoxWithConstraints",
    )
    assertTrue(
      Regex("availableWidth\\s*=\\s*maxWidth").containsMatchIn(row),
      "ExerciseRow must pass the measured width to IslandRow",
    )
  }
}
