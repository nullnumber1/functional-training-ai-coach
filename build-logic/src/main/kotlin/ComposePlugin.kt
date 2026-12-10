import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

/** Jetpack Compose for an Android module. Apply after an android plugin. */
class ComposePlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    target.extensions.configure<CommonExtension> { buildFeatures.compose = true }
    target.extensions.configure<ComposeCompilerGradlePluginExtension> {
      stabilityConfigurationFiles.add(
        target.rootProject.layout.projectDirectory.file("compose_stability.conf"),
      )
    }
    target.tasks.withType<KotlinCompile>().configureEach {
      compilerOptions {
        optIn.addAll(
          "androidx.compose.material3.ExperimentalMaterial3Api",
          "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
          "androidx.compose.foundation.ExperimentalFoundationApi",
          "androidx.compose.animation.ExperimentalSharedTransitionApi",
        )
      }
    }
    val libs = target.libs
    target.dependencies.apply {
      add("implementation", platform(libs.lib("compose-bom")))
      add("implementation", libs.bundle("compose"))
      add("debugImplementation", libs.lib("compose-ui-tooling"))
      add("debugImplementation", libs.lib("compose-ui-test-manifest"))
      add("testImplementation", platform(libs.lib("compose-bom")))
      add("lintChecks", libs.lib("compose-lint-checks"))
    }
  }
}
