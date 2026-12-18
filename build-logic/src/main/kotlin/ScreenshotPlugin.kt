import com.android.build.api.dsl.CommonExtension
import io.github.takahirom.roborazzi.RoborazziExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType

private const val LAYOUT_MATRIX_PROPERTY = "layout.matrix"
private const val FAST_MODE = "fast"
private const val FULL_MODE = "full"

// Mirrors `LayoutMatrix.cases()` in the core/ui test fixtures; keep these counts in sync.
private const val FAST_POINT_COUNT = 2
private const val FULL_POINT_COUNT = 30

private fun matrixPointCount(mode: String): Int =
  when (mode) {
    FAST_MODE -> FAST_POINT_COUNT
    FULL_MODE -> FULL_POINT_COUNT
    else ->
      throw IllegalArgumentException(
        "Unsupported $LAYOUT_MATRIX_PROPERTY=$mode; allowed values: $FAST_MODE, $FULL_MODE",
      )
  }

/**
 * JVM screenshot tests with Roborazzi + Robolectric. Gate task: `verifyRoborazziDebug`. Record with
 * `recordRoborazziDebug`. Golden images live in `src/test/screenshots/` and are recorded on one
 * machine only (fonts differ across OSes).
 */
class ScreenshotPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    val matrixMode = target.providers.gradleProperty(LAYOUT_MATRIX_PROPERTY).orElse(FAST_MODE).get()
    // Info level: the CI test step prints the mode once, at lifecycle level. Every Gradle
    // invocation configures this plugin, so a lifecycle line here also appeared in ktfmt, detekt,
    // lint and assemble logs, where it showed the default mode instead of the test mode (#506).
    target.logger.info(
      "${target.path}: $LAYOUT_MATRIX_PROPERTY=$matrixMode (${matrixPointCount(matrixMode)} points)",
    )
    target.pluginManager.apply("io.github.takahirom.roborazzi")
    target.extensions.configure<RoborazziExtension> {
      outputDir.set(target.layout.projectDirectory.dir("src/test/screenshots"))
    }
    target.extensions.configure<CommonExtension> {
      testOptions.unitTests.isIncludeAndroidResources = true
    }
    // Roborazzi captures into build/intermediates/roborazzi (a test task output) and finalize
    // copies that directory into outputDir. It is never cleared, so captures of renamed tests
    // stayed, went into build-cache entries and came back into src/test/screenshots on every
    // restore (#139). Clearing it first keeps the outputs to this run's captures; the extra action
    // also changes the cache key, so the polluted entries are no longer used. Only the Debug test
    // task clears it: the directory is shared by every Test task of the module, and a Release run
    // before Debug is finalized would wipe the Debug captures (#143).
    val captures = target.layout.buildDirectory.dir("intermediates/roborazzi")
    target.tasks.withType<Test>().configureEach {
      systemProperty("robolectric.graphicsMode", "NATIVE")
      systemProperty("robolectric.pixelCopyRenderMode", "hardware")
      systemProperty(LAYOUT_MATRIX_PROPERTY, matrixMode)
      if (name == "testDebugUnitTest") doFirst { captures.get().asFile.deleteRecursively() }
    }
    registerGoldenGuard(target)
    target.dependencies.add("testImplementation", target.libs.bundle("testing-screenshot"))
    target.pluginManager.withPlugin("dev.detekt") { registerPreviewCoverageCheck(target) }
  }
}

/** Fails `verifyRoborazziDebug` when it changed the golden directory (#139). */
private fun registerGoldenGuard(project: Project) {
  val goldens = project.layout.projectDirectory.dir("src/test/screenshots")
  val record = project.layout.buildDirectory.file("roborazzi-guard/debug-goldens.txt")
  val before =
    project.tasks.register("snapshotGoldensDebug", ScreenshotTreeCheckTask::class.java) {
      this.goldens.set(goldens)
      this.record.set(record)
      snapshot.set(true)
    }
  val after =
    project.tasks.register("checkGoldensDebug", ScreenshotTreeCheckTask::class.java) {
      this.goldens.set(goldens)
      this.record.set(record)
      snapshot.set(false)
      dependsOn(before)
      mustRunAfter(project.tasks.matching { it.name in GUARDED_AFTER })
    }
  project.tasks.matching { it.name == "testDebugUnitTest" }.configureEach { mustRunAfter(before) }
  project.tasks
    .matching { it.name == "verifyRoborazziDebug" }
    .configureEach {
      dependsOn(before)
      finalizedBy(after)
    }
}

private val GUARDED_AFTER =
  setOf("testDebugUnitTest", "verifyRoborazziDebug", "finalizeTestRoborazziDebug")
