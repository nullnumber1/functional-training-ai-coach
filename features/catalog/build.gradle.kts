plugins { id("aifit.feature") }

dependencies {
  implementation(projects.core.data)
  implementation(projects.core.catalog)
  testImplementation(testFixtures(projects.core.ui))
}
