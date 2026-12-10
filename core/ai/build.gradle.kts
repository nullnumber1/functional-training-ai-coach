plugins { id("aifit.android.library") }

dependencies {
  api(projects.core.model)
  implementation(projects.core.data)
  implementation(projects.core.catalog)
  implementation(libs.metro.runtime)
  implementation(libs.bundles.ktor)
  testImplementation(libs.ktor.client.mock)
}
