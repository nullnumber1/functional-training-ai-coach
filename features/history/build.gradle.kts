plugins { id("aifit.feature") }

dependencies {
  implementation(projects.core.data)
  testImplementation(testFixtures(projects.core.ui))
}
