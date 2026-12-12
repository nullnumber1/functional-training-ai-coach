plugins { id("aifit.feature") }

dependencies {
  implementation(projects.core.data)
  implementation(projects.core.ai)
  implementation(projects.core.speech)
  testImplementation(testFixtures(projects.core.ui))
}
