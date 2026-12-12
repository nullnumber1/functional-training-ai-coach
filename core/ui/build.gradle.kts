plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

android { testFixtures { enable = true } }

dependencies {
  api(libs.materialKolor)
  implementation(projects.core.model)
  implementation(libs.navigation3.ui)
  testFixturesImplementation(platform(libs.compose.bom))
  testFixturesImplementation(libs.bundles.compose)
  testFixturesImplementation(libs.compose.ui.test.junit4)
  testFixturesImplementation(libs.junit)
}
