import org.gradle.api.Plugin
import org.gradle.api.Project

/** Pure Kotlin module (no Android): domain model, timer engine. Fast JVM tests. */
class JvmLibraryPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("org.jetbrains.kotlin.jvm")
    // Android Lint also runs on pure Kotlin modules; `lintDebug` keeps one gate command.
    target.pluginManager.apply("com.android.lint")
    target.kotlinSetup()
    // One gate command for every module type: JVM modules answer to `testDebugUnitTest` too.
    target.tasks.register("testDebugUnitTest") {
      group = "verification"
      dependsOn("test")
    }
    target.tasks.register("lintDebug") {
      group = "verification"
      dependsOn("lint")
    }
    checkModuleDependencies(target)
  }
}
