import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails on design-token violations in a feature's production sources and resource XMLs (see
 * [DesignTokenRules]). Hooked into `detekt`, so it is part of the gate.
 */
@CacheableTask
abstract class DesignTokenCheckTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val sources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val resources: ConfigurableFileCollection

  @get:OutputFile abstract val report: RegularFileProperty

  @TaskAction
  fun check() {
    val problems =
      sources.files
        .filter { it.extension == "kt" || it.extension == "java" }
        .sortedBy { it.path }
        .flatMap { file ->
          DesignTokenRules.scan(file.readText()).map { "${file.path}:${it.line} — ${it.message}" }
        } +
        resources.files
          .filter { it.extension == "xml" }
          .sortedBy { it.path }
          .flatMap { file ->
            DesignTokenRules.scanResource(file.path, file.readText()).map {
              "${file.path}:${it.line} — ${it.message}"
            }
          }
    report.get().asFile.writeText(problems.joinToString("\n"))
    if (problems.isNotEmpty()) {
      throw GradleException("Design token violations:\n" + problems.joinToString("\n"))
    }
  }
}

internal fun registerDesignTokenCheck(project: Project) {
  val task =
    project.tasks.register("designTokenCheck", DesignTokenCheckTask::class.java) {
      group = "verification"
      // Every production source set (main, debug, release, flavors); tests may use literals.
      sources.from(
        project.fileTree("src") {
          include("*/kotlin/**", "*/java/**")
          exclude("test*/**", "androidTest*/**")
        },
      )
      resources.from(
        project.fileTree("src") {
          include("*/res/values*/*.xml", "*/res/drawable*/*.xml")
          exclude("test*/**", "androidTest*/**")
        },
      )
      report.set(project.layout.buildDirectory.file("reports/designTokens.txt"))
    }
  project.tasks.named("detekt").configure { dependsOn(task) }
}
