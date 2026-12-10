import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Formatting with ktfmt (Google style). Gate task: `ktfmtCheck`; fix with `ktfmtFormat`. */
class KtfmtPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("com.diffplug.spotless")
    val ktfmt = target.libs.version("ktfmt")
    target.extensions.configure<SpotlessExtension> {
      kotlin {
        target("src/**/*.kt")
        ktfmt(ktfmt).googleStyle()
      }
      kotlinGradle {
        target("*.kts")
        ktfmt(ktfmt).googleStyle()
      }
    }
    target.tasks.register("ktfmtCheck") {
      group = "verification"
      dependsOn("spotlessCheck")
    }
    target.tasks.register("ktfmtFormat") {
      group = "formatting"
      dependsOn("spotlessApply")
    }
  }
}
