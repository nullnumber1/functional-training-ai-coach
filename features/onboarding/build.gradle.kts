import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.testing.Test

plugins { id("aifit.feature") }

android {
  buildTypes {
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  implementation(projects.core.data)
  implementation(projects.core.ai)
  implementation(projects.core.speech)
  testImplementation(testFixtures(projects.core.ui))
}

// PersonalSampleTextTest scans every module's src tree, not only this module's sources. Declaring
// the same trees as an input keeps the guard from being up to date when another module changes.
val guardSources =
  rootProject.fileTree(rootProject.rootDir) {
    include("**/src/**")
    exclude("**/build/**", ".git/**", "**/.gradle/**")
  }

tasks.withType<Test>().configureEach {
  inputs
    .files(guardSources)
    .withPropertyName("personalSampleGuardSources")
    .withPathSensitivity(PathSensitivity.RELATIVE)
}
