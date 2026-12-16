import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Static analysis with the shared `config/detekt/detekt.yml`. No baselines: the project started
 * clean, so every finding is fixed or suppressed on the exact expression with a reason.
 * `codeRulesCheck` ([CodeRules]) runs with `detekt` in every module.
 */
class DetektPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("dev.detekt")
    target.extensions.configure<DetektExtension> {
      buildUponDefaultConfig.set(true)
      parallel.set(true)
      config.setFrom(target.rootProject.layout.projectDirectory.file("config/detekt/detekt.yml"))
    }
    // Custom rules are loaded in detekt's own classloader, not on the compile classpath.
    target.dependencies.add("detektPlugins", target.project(":detekt-rules"))
    registerCodeRulesCheck(target)
  }
}
