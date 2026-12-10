import com.android.build.api.dsl.ApplicationDefaultConfig
import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

internal fun Project.androidSetup() {
  kotlinSetup()
  val bytecode = libs.version("jvm-bytecode")
  extensions.configure<CommonExtension> {
    namespace = moduleNamespace()
    val sdk = libs.version("sdk-compile")
    val major = sdk.substringBefore('.').toInt()
    val minor = sdk.substringAfter('.', missingDelimiterValue = "").toIntOrNull()
    compileSdk { version = release(major) { minorApiLevel = minor } }
    compileOptions.apply {
      sourceCompatibility = JavaVersion.toVersion(bytecode)
      targetCompatibility = JavaVersion.toVersion(bytecode)
    }
    defaultConfig.apply {
      minSdk = libs.version("sdk-min").toInt()
      if (this is ApplicationDefaultConfig) targetSdk = libs.version("sdk-target").toInt()
    }
    testOptions.apply {
      unitTests.isReturnDefaultValues = false
      unitTests.isIncludeAndroidResources = true
    }
    lint.apply {
      lintConfig = rootProject.layout.projectDirectory.file("lint.xml").asFile
      warningsAsErrors = true
      abortOnError = true
      checkDependencies = false
    }
  }
  dependencies.apply {
    add("implementation", libs.lib("coroutines-android"))
    add("implementation", libs.lib("androidx-core"))
    add("testImplementation", libs.bundle("testing-android"))
  }
}
