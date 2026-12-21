import info.solidsoft.gradle.pitest.PitestPluginExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Mutation testing with PIT for pure Kotlin JVM modules. Report only: no mutation threshold is
 * configured, so a low score never fails the build; the nightly workflow publishes the reports.
 *
 * Only the module's own package is mutated, so a module never mutates classes of its dependencies.
 * Applied by `:core:model` and `:core:timer` only, never by an Android module.
 */
class MutationPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    check(target.plugins.hasPlugin("org.jetbrains.kotlin.jvm")) {
      "${target.path}: mutation testing is for pure Kotlin JVM modules; apply aifit.jvm.library first"
    }
    target.pluginManager.apply("info.solidsoft.pitest")
    val packageName = MutationTargets.packageName(target.path)
    target.extensions.configure<PitestPluginExtension> {
      targetClasses.set(setOf("$packageName.*"))
      excludedClasses.set(MutationTargets.excludedClasses())
      // Kotlin inserts null checks as Intrinsics calls: mutating them tests the compiler, not us.
      avoidCallsTo.set(setOf("kotlin.jvm.internal"))
      // The shared CI runner has a memory budget: at most two PIT minions.
      threads.set(2)
      outputFormats.set(setOf("HTML", "XML"))
      timestampedReports.set(false)
    }
  }
}

/** Pure rule: the root package a module mutates, derived from its Gradle path. */
internal object MutationTargets {
  const val ROOT_PACKAGE = "com.nullnumber1.aifit"

  /**
   * kotlinx-serialization generates a nested serializer class for every serializable type, named
   * `<Type>$$serializer`. A Kotlin identifier cannot contain '$', so this pattern cannot match a
   * hand-written class.
   */
  const val GENERATED_SERIALIZER_CLASS = "*\$\$serializer"

  fun packageName(projectPath: String): String = ROOT_PACKAGE + projectPath.replace(':', '.')

  fun excludedClasses(): Set<String> = setOf(GENERATED_SERIALIZER_CLASS)
}
