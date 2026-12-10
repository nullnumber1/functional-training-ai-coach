import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

/** Kotlin settings shared by JVM and Android modules. */
internal fun Project.kotlinSetup() {
  pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
  pluginManager.apply("dev.zacsweers.metro")
  pluginManager.apply("aifit.ktfmt")
  pluginManager.apply("aifit.detekt")

  val bytecode = libs.version("jvm-bytecode")
  tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
      jvmTarget.set(JvmTarget.fromTarget(bytecode))
      optIn.addAll(
        "kotlin.RequiresOptIn",
        "kotlin.time.ExperimentalTime",
        "kotlinx.coroutines.ExperimentalCoroutinesApi",
        "kotlinx.serialization.ExperimentalSerializationApi",
      )
      // Not switchable by a Gradle property: weakening the gate must be a reviewed code change.
      allWarningsAsErrors.set(true)
    }
  }
  extensions.configure<KotlinProjectExtension> {
    jvmToolchain { languageVersion.set(JavaLanguageVersion.of(libs.version("jvm-toolchain"))) }
  }
  tasks.withType<Test>().configureEach {
    // Shared machine: bounded forks and heap (Robolectric needs ~1–2 GiB per fork).
    maxParallelForks =
      (Runtime.getRuntime().availableProcessors() / CORES_PER_TEST_FORK).coerceAtLeast(1)
    maxHeapSize = "2g"
  }
  dependencies.apply {
    add("implementation", libs.lib("coroutines-core"))
    add("implementation", libs.lib("serialization-json"))
    add("testImplementation", libs.bundle("testing-jvm"))
  }
}

private const val CORES_PER_TEST_FORK = 4
