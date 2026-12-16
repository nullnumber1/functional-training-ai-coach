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
  implementation(libs.maplibre.android.sdk)
  testImplementation(testFixtures(projects.core.ui))
}
