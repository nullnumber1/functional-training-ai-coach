plugins {
  id("aifit.android.library")
  id("aifit.compose")
  id("aifit.screenshot")
}

dependencies {
  api(libs.materialKolor)
  implementation(projects.core.model)
  // Shared place editor uses the F2 starting set from the inventory module.
  implementation(projects.core.data)
  implementation(libs.navigation3.ui)
}
