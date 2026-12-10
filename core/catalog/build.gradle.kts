plugins { id("aifit.android.library") }

dependencies {
  api(projects.core.model)
  implementation(libs.metro.runtime)
}
