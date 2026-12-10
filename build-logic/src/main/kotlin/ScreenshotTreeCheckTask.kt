import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

/**
 * Records the golden directory before screenshot tests ([snapshot] = true) and, after
 * `verifyRoborazzi*`, fails if verification added, changed or removed any file there (#139).
 */
@UntrackedTask(because = "compares the golden directory before and after verification")
abstract class ScreenshotTreeCheckTask : DefaultTask() {
  @get:Internal abstract val goldens: DirectoryProperty

  @get:Internal abstract val record: RegularFileProperty

  @get:Input abstract val snapshot: Property<Boolean>

  @TaskAction
  fun run() {
    val current = ScreenshotTreeRules.fingerprint(goldens.get().asFile)
    val file = record.get().asFile
    if (snapshot.get()) {
      file.parentFile.mkdirs()
      file.writeText(ScreenshotTreeRules.serialize(current))
      return
    }
    if (!file.exists()) throw GradleException("No golden snapshot at $file: the guard did not run")
    val changes = ScreenshotTreeRules.changes(ScreenshotTreeRules.parse(file.readText()), current)
    if (changes.isNotEmpty()) {
      throw GradleException(
        "Screenshot verification changed ${goldens.get().asFile} (#139):\n" +
          changes.joinToString("\n"),
      )
    }
  }
}
