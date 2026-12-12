plugins {
  id("aifit.android.library")
  id("aifit.room")
}

dependencies {
  api(projects.core.model)
  implementation(projects.core.catalog)
  implementation(libs.metro.runtime)
  implementation(libs.datastore.preferences)
  implementation(libs.bundles.ktor)
  testImplementation(libs.ktor.client.mock)
}

// RoomSchemaGuardTest must read the committed schemas/ directory, not the copy in test assets.
// The test JVM's working directory is not the module directory, so hand it the absolute path.
tasks.withType<Test>().configureEach {
  systemProperty(
    "aifit.schemasDir",
    project.layout.projectDirectory.dir("schemas").asFile.absolutePath,
  )
}
