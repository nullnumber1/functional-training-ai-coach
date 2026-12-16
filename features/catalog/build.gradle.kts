plugins { id("aifit.feature") }

android {
  buildTypes {
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  implementation(projects.core.data)
  implementation(projects.core.catalog)
  testImplementation(testFixtures(projects.core.ui))
}
