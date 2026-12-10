plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

dependencies {
  implementation(projects.core.model)
  implementation(libs.glance.appwidget)
  implementation(libs.glance.material3)
  implementation(libs.metro.runtime)
  testImplementation(libs.glance.appwidget.testing)
}
