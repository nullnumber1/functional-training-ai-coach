rootProject.name = "build-logic"

dependencyResolutionManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
  // versionCatalogs is an incubating Gradle API; the build toolchain pins this version.
  @Suppress("UnstableApiUsage")
  versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}
