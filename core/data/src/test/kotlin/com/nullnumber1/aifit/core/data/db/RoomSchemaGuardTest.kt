package com.nullnumber1.aifit.core.data.db

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Gate against a silent schema overwrite. KSP rewrites `core/data/schemas/` whenever an entity
 * changes, even when [AifitDatabase.VERSION] stays the same; the build then copies that generated
 * schema into unit-test assets. Pinning the identity hash of the current version therefore fails
 * the `testDebugUnitTest` gate step on an entity change without a version bump and a migration.
 *
 * To evolve the schema deliberately: bump the version, add a migration and its test case, then
 * update [EXPECTED_IDENTITY_HASH] to the hash in the newly exported schema in the same commit.
 */
class RoomSchemaGuardTest {

  @Test
  fun `current schema keeps the committed identity hash`() =
    assertEquals(
      EXPECTED_IDENTITY_HASH,
      identityHash(AifitDatabase.VERSION),
      "core/data/schemas/.../${AifitDatabase.VERSION}.json changed without a version bump",
    )

  @Test
  fun `exported schema files cover exactly the known versions`() {
    val exported =
      schemaDir
        .listFiles { file -> file.extension == "json" }
        .orEmpty()
        .map { it.nameWithoutExtension.toInt() }
        .sorted()
    assertEquals((1..AifitDatabase.VERSION).toList(), exported)
  }

  /** KSP writes straight into the committed `schemas/` directory, unlike the copied test assets. */
  private fun identityHash(version: Int): String {
    val database = DbJson.parseToJsonElement(schemaFile(version).readText()).jsonObject
    return database.getValue("database").jsonObject.getValue("identityHash").jsonPrimitive.content
  }

  private fun schemaFile(version: Int) = File(schemaDir, "$version.json")

  /**
   * Gradle passes the absolute `schemas/` path; deriving it from CWD tied the test to the runner.
   */
  private val schemaDir: File
    get() {
      val path =
        System.getProperty("aifit.schemasDir")
          ?: error("schemas dir not found: Gradle property aifit.schemasDir is not set")
      val dir = File(File(path), AifitDatabase::class.java.name)
      check(dir.isDirectory) { "schemas dir not found: ${dir.absolutePath}" }
      return dir
    }

  private companion object {
    const val EXPECTED_IDENTITY_HASH = "23d9d8976604eb681bf01267b57b9bbe"
  }
}
