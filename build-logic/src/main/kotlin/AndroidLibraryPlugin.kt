import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("com.android.library")
    target.androidSetup()
    checkModuleDependencies(target)
    target.extensions.configure<LibraryExtension> {
      androidResources.enable =
        target.layout.projectDirectory.dir("src/main/res").asFile.isDirectory
    }
  }
}
