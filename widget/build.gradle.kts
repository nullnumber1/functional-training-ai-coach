plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

dependencies {
  implementation(projects.core.model)
  implementation(projects.core.ui)
  implementation(libs.glance.appwidget)
  implementation(libs.glance.material3)
  implementation(libs.metro.runtime)
  testImplementation(testFixtures(projects.core.ui))
  testImplementation(libs.glance.appwidget.testing)
}
