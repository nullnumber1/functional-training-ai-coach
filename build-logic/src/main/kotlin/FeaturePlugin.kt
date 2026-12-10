import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.project

/** A user-facing feature: Android library + Compose + screenshots + design-token check. */
class FeaturePlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("aifit.android.library")
    target.pluginManager.apply("aifit.compose")
    target.pluginManager.apply("aifit.screenshot")
    target.dependencies.apply {
      listOf(":core:model", ":core:ui", ":navigation").forEach {
        add("implementation", project(it))
      }
      add("implementation", target.libs.lib("metro-runtime"))
    }
    registerDesignTokenCheck(target)
  }
}
