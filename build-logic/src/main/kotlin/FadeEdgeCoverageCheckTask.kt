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
 * Fails when a production file applies `fadeOverflowToBackground` without a covered layout test or
 * a covered entry names a test class that does not exist (see [FadeEdgeCoverageRules]). Hooked into
 * the root `detekt` gate task.
 */
@CacheableTask
abstract class FadeEdgeCoverageCheckTask : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val sources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val testSources: ConfigurableFileCollection

  @get:OutputFile abstract val report: RegularFileProperty

  @TaskAction
  fun check() {
    fun read(files: ConfigurableFileCollection) =
      files.files
        .filter { it.extension == "kt" }
        .sortedBy { it.path }
        .map { it.path to it.readText() }
    val problems = FadeEdgeCoverageRules.check(read(sources), read(testSources))
    report.get().asFile.writeText(problems.joinToString("\n"))
    if (problems.isNotEmpty()) {
      throw GradleException(
        "Scroll-edge fades without a layout test:\n" + problems.joinToString("\n"),
      )
    }
  }
}
