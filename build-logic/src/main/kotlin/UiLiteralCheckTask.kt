import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails on literal UI text in production Kotlin sources (see [UiLiteralRules]). Hooked into the
 * root `detekt` gate task.
 */
@CacheableTask
abstract class UiLiteralCheckTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val sources: ConfigurableFileCollection

  @get:OutputFile abstract val report: RegularFileProperty

  @TaskAction
  fun check() {
    val problems =
      sources.files
        .filter { it.extension == "kt" }
        .sortedBy { it.path }
        .flatMap { file ->
          UiLiteralRules.scan(file.readText()).map { "${file.path}:${it.line} — ${it.message}" }
        }
    report.get().asFile.writeText(problems.joinToString("\n"))
    if (problems.isNotEmpty()) {
      throw GradleException("UI text literals:\n" + problems.joinToString("\n"))
    }
  }
}
