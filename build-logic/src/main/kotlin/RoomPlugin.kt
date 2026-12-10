import androidx.room.gradle.RoomExtension
import androidx.room.gradle.RoomSchemaCopyTask
import androidx.room.gradle.RoomSimpleCopyTask
import com.android.build.api.variant.HasUnitTest
import com.android.build.api.variant.LibraryAndroidComponentsExtension
import com.google.devtools.ksp.gradle.KspAATask
import java.io.File
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Room with exported schemas in `schemas/` (committed; migrations are tested against them). The
 * schemas are also unit-test assets, so `MigrationTestHelper` runs under Robolectric.
 */
class RoomPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    target.pluginManager.apply("com.google.devtools.ksp")
    target.pluginManager.apply("androidx.room")
    keepKspClassOutputOffItsClasspath(target)
    target.extensions.configure<RoomExtension> {
      schemaDirectory(target.layout.projectDirectory.dir("schemas").asFile.path)
    }
    target.pluginManager.withPlugin("com.android.library") { addSchemasToUnitTestAssets(target) }
    val libs = target.libs
    target.dependencies.apply {
      add("implementation", libs.lib("room-runtime"))
      add("implementation", libs.lib("room-ktx"))
      add("ksp", libs.lib("room-compiler"))
      add("testImplementation", libs.lib("room-testing"))
    }
  }

  /**
   * KSP feeds its own class output (`build/generated/ksp/<variant>/classes`) back into its
   * libraries through the compile classpath, and its filter drops that directory only while it
   * exists and is empty. Gradle creates the directory before the action and a successful run
   * deletes it, so the classpath structure KSP snapshots depends on whether the directory existed
   * when the (configuration-cached) libraries and the structure were evaluated. When it differs
   * from the previous run, the incremental run fails in the Kotlin classpath snapshot diff with
   * "Number of loaded files in snapshots differs" (#133). Excluding the directory always removes
   * that dependency; the guard fails the build if the exclusion stops applying (another KSP task
   * type or a reset of the libraries).
   */
  private fun keepKspClassOutputOffItsClasspath(project: Project) {
    // KSP fills its libraries in a configure action added when AGP's variant callbacks register the
    // task; an action added after evaluation runs after it and sees the full list.
    project.afterEvaluate {
      project.tasks
        .matching { KspClasspath.isKspTaskName(it.name) }
        .configureEach {
          val task =
            this as? KspAATask
              ?: error("$path is not a KspAATask: re-check the #133 classpath fix for this KSP")
          val libraries = task.kspConfig.libraries
          val classOutput = task.kspConfig.classOutputDir
          val original = project.files(libraries.from.toList())
          libraries.setFrom(
            original.filter { KspClasspath.keep(it, classOutput.get().asFile) },
          )
          task.doFirst {
            val own = classOutput.get().asFile
            val leaked = libraries.files.filter { !KspClasspath.keep(it, own) }
            check(leaked.isEmpty()) { "KSP class output is on its own classpath (#133): $leaked" }
          }
        }
    }
  }

  /**
   * Unit-test assets are a copy of `schemas/` made after KSP of the same variant and Room's
   * `copyRoomSchemas` have run. A static `schemas/` source directory had no task dependency: the
   * first test run after a schema change read a missing or stale `N.json`.
   */
  private fun addSchemasToUnitTestAssets(project: Project) {
    val schemas = project.tasks.named("copyRoomSchemas", RoomSchemaCopyTask::class.java)
    project.extensions.configure<LibraryAndroidComponentsExtension> {
      onVariants { variant ->
        val unitTest = (variant as? HasUnitTest)?.unitTest ?: return@onVariants
        val name = variant.name.replaceFirstChar(Char::uppercase)
        val copy =
          project.tasks.register(
            "copyRoomSchemasToUnitTestAssets$name",
            RoomSimpleCopyTask::class.java,
          ) {
            // Neither link is a declared output: KSP writes the schema of this variant and is
            // finalized by copyRoomSchemas, which updates schemas/. Both must run before the copy.
            dependsOn("ksp${name}Kotlin", schemas)
            inputDirectory.set(schemas.flatMap { it.schemaDirectory })
          }
        unitTest.sources.assets?.addGeneratedSourceDirectory(
          copy,
          RoomSimpleCopyTask::outputDirectory,
        )
      }
    }
  }
}

/** Pure rules for [RoomPlugin.keepKspClassOutputOffItsClasspath], unit-tested in build-logic. */
internal object KspClasspath {
  private val kspTask = Regex("ksp(?:[A-Z]\\w*)?Kotlin")

  fun isKspTaskName(name: String): Boolean = kspTask.matches(name)

  /**
   * Whether [entry] may stay on the classpath of the KSP task whose class output is [classOutput].
   */
  fun keep(entry: File, classOutput: File): Boolean =
    entry.normalize() != classOutput.normalize() &&
      !entry.normalize().startsWith(classOutput.normalize())
}
