plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

dependencies {
  api(libs.materialKolor)
  implementation(projects.core.model)
  implementation(libs.navigation3.ui)
}
