plugins { id("aifit.feature") }

android {
  buildTypes {
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  implementation(projects.core.data)
  testImplementation(testFixtures(projects.core.ui))
}
