plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

android {
  testFixtures { enable = true }
  buildTypes {
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  api(libs.materialKolor)
  implementation(projects.core.model)
  // Shared place editor uses the F2 starting set from the inventory module.
  implementation(projects.core.data)
  implementation(libs.navigation3.ui)
  testFixturesImplementation(platform(libs.compose.bom))
  testFixturesImplementation(libs.bundles.compose)
  testFixturesImplementation(libs.compose.ui.test.junit4)
  testFixturesImplementation(libs.compose.ui.test.junit4.accessibility)
  testFixturesImplementation(libs.junit)
  testFixturesImplementation(libs.robolectric)
}
