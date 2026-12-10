import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations

/**
 * Runs [RepoGuardRules] on the change from the merge base with [baseRef] to the working tree, and
 * on all tracked files for baselines. Part of the root `detekt` gate step. A missing [baseRef]
 * fails the task: a check that silently skips is a gate hole.
 */
@UntrackedTask(because = "reads git state, which is not a file input")
abstract class RepoGuardCheckTask @Inject constructor(private val exec: ExecOperations) :
  DefaultTask() {
  @get:Input abstract val baseRef: Property<String>

  @get:Internal abstract val repository: DirectoryProperty

  @TaskAction
  fun check() {
    val root = repository.get().asFile
    val base = git(root, "merge-base", "HEAD", baseRef.get()).trim()
    val diff =
      git(
        root,
        "-c",
        "core.quotePath=false",
        "diff",
        "--unified=0",
        "--no-color",
        "--no-ext-diff",
        base,
      )
    val changed =
      git(
          root,
          "-c",
          "core.quotePath=false",
          "diff",
          "--name-only",
          "--diff-filter=AM",
          "--no-renames",
          base,
        )
        .lines()
        .filter { it.isNotBlank() }
        .associateWith { File(root, it).length() }
    val tracked =
      git(root, "-c", "core.quotePath=false", "ls-files").lines().filter { it.isNotBlank() }
    val addedLines = RepoGuardRules.addedLines(diff)
    val problems =
      RepoGuardRules.secrets(addedLines) +
        RepoGuardRules.baselineConfiguration(addedLines) +
        RepoGuardRules.changedFiles(changed) +
        RepoGuardRules.baselines(tracked) +
        ModulePluginRules.modulesWithoutAifitPlugin(moduleBuildFiles(root)).map {
          "$it — module must apply an aifit.* plugin"
        }
    if (problems.isNotEmpty()) {
      throw GradleException("Repository guard violations:\n" + problems.joinToString("\n"))
    }
  }

  /** Module build scripts one or two levels below the root, keyed by a relative path. */
  private fun moduleBuildFiles(root: File): Map<String, String> {
    val modules = root.listFiles().orEmpty().filter { it.isDirectory }
    val files = modules.flatMap { dir ->
      listOf(File(dir, "build.gradle.kts")) +
        dir.listFiles().orEmpty().filter { it.isDirectory }.map { File(it, "build.gradle.kts") }
    }
    return files
      .filter { it.isFile }
      .associate { file ->
        file.relativeTo(root).path.replace(File.separatorChar, '/') to file.readText()
      }
  }

  private fun git(root: File, vararg args: String): String {
    val out = ByteArrayOutputStream()
    val result = exec.exec {
      workingDir = root
      commandLine("git", *args)
      standardOutput = out
      isIgnoreExitValue = true
    }
    if (result.exitValue != 0) {
      throw GradleException("git ${args.joinToString(" ")} failed (exit ${result.exitValue})")
    }
    return out.toString(Charsets.UTF_8)
  }
}
