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

/** Fails on [CodeRules] violations in a module. Hooked into `detekt`, so it is part of the gate. */
@CacheableTask
abstract class CodeRulesCheckTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val productionSources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val testSources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val productionResources: ConfigurableFileCollection

  @get:OutputFile abstract val report: RegularFileProperty

  @TaskAction
  fun check() {
    fun report(files: Set<java.io.File>, scan: (String) -> List<CodeRules.Violation>) =
      files
        .sortedBy { it.path }
        .flatMap { file ->
          scan(file.readText()).map { "${file.path}:${it.line} — ${it.message}" }
        }
    val problems =
      report(productionSources.files) { CodeRules.scanSource(it, production = true) } +
        report(testSources.files) { CodeRules.scanSource(it, production = false) } +
        report(productionResources.files, CodeRules::scanResource)
    report.get().asFile.writeText(problems.joinToString("\n"))
    if (problems.isNotEmpty()) {
      throw GradleException("Code rule violations:\n" + problems.joinToString("\n"))
    }
  }
}

internal fun registerCodeRulesCheck(project: Project) {
  val tests = arrayOf("test*/**", "androidTest*/**")
  val task =
    project.tasks.register("codeRulesCheck", CodeRulesCheckTask::class.java) {
      group = "verification"
      productionSources.from(
        project.fileTree("src") {
          include("*/kotlin/**/*.kt", "*/java/**/*.kt", "*/java/**/*.java")
          exclude(*tests)
        },
      )
      testSources.from(
        project.fileTree("src") {
          include("test*/**/*.kt", "androidTest*/**/*.kt", "test*/**/*.java")
        },
      )
      productionResources.from(
        project.fileTree("src") {
          include("*/res/**/*.xml", "*/assets/**/*.json", "*/AndroidManifest.xml")
          exclude(*tests)
        },
      )
      report.set(project.layout.buildDirectory.file("reports/codeRules.txt"))
    }
  project.tasks.named("detekt").configure { dependsOn(task) }
}
