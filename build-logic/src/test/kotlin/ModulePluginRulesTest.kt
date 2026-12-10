import kotlin.test.Test
import kotlin.test.assertEquals

class ModulePluginRulesTest {

  @Test
  fun `modules without an aifit plugin are reported`() {
    val fixtures =
      mapOf(
        "features/x/build.gradle.kts" to """plugins { id("com.android.library") }""",
        "core/y/build.gradle.kts" to """plugins { kotlin("jvm") }""",
        "widget/build.gradle.kts" to "dependencies { implementation(\"x\") }",
      )
    assertEquals(fixtures.keys.toList(), ModulePluginRules.modulesWithoutAifitPlugin(fixtures))
  }

  @Test
  fun `modules with an aifit plugin pass`() {
    val fixtures =
      mapOf(
        "features/workout/build.gradle.kts" to """plugins { id("aifit.feature") }""",
        "app/build.gradle.kts" to
          """
          plugins {
            id("aifit.android.app")
            id("aifit.compose")
            id("aifit.screenshot")
          }
          """
            .trimIndent(),
        "core/model/build.gradle.kts" to """plugins { id("aifit.jvm.library") }""",
      )
    assertEquals(emptyList(), ModulePluginRules.modulesWithoutAifitPlugin(fixtures))
  }

  @Test
  fun `the root build and build logic are not checked`() {
    val fixtures =
      mapOf(
        "build.gradle.kts" to """plugins { id("com.android.application") }""",
        "build-logic/build.gradle.kts" to """plugins { `kotlin-dsl` }""",
        "build-logic/src/main/kotlin/Rule.kt" to """plugins { id("com.android.library") }""",
      )
    assertEquals(emptyList(), ModulePluginRules.modulesWithoutAifitPlugin(fixtures))
  }
}
