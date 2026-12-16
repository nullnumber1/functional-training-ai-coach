plugins { id("aifit.feature") }

android {
  buildTypes {
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  implementation(projects.core.timer)
  implementation(projects.core.data)
  implementation(projects.core.ai)
  implementation(projects.core.speech)
  testImplementation(testFixtures(projects.core.ui))
}
