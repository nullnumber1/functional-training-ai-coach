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

/** Gate check for [PreviewCoverageRules]; hooked into `detekt` of Compose UI modules. */
@CacheableTask
abstract class PreviewCoverageCheckTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val mainSources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val testSources: ConfigurableFileCollection

  @get:OutputFile abstract val report: RegularFileProperty

  @TaskAction
  fun check() {
    val problems =
      PreviewCoverageRules.check(
        main = mainSources.files.filter { it.extension == "kt" }.map { it.readText() },
        tests = testSources.files.filter { it.extension == "kt" }.map { it.readText() },
      )
    report.get().asFile.writeText(problems.joinToString("\n"))
    if (problems.isNotEmpty()) {
      throw GradleException(
        "Composables without preview or screenshot test:\n" + problems.joinToString("\n"),
      )
    }
  }
}

internal fun registerPreviewCoverageCheck(project: Project) {
  val task =
    project.tasks.register("previewCoverageCheck", PreviewCoverageCheckTask::class.java) {
      group = "verification"
      mainSources.from(
        project.fileTree("src") {
          include("*/kotlin/**")
          exclude("test*/**", "androidTest*/**")
        },
      )
      testSources.from(project.fileTree("src/test/kotlin"))
      report.set(project.layout.buildDirectory.file("reports/previewCoverage.txt"))
    }
  project.tasks.named("detekt").configure { dependsOn(task) }
}
