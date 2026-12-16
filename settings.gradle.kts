rootProject.name = "ai-fitness-assistant"

// enableFeaturePreview is an incubating Gradle API; the build toolchain pins this version.
@Suppress("UnstableApiUsage") enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
  includeBuild("build-logic")
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  // repositoriesMode is an incubating Gradle API; the build toolchain pins this version.
  @Suppress("UnstableApiUsage") repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    // sherpa-onnx is not on Maven Central: its AAR is a GitHub release asset. Gradle caches it
    // like any other artifact; nothing is committed.
    ivy("https://github.com/k2-fsa/sherpa-onnx/releases/download") {
      name = "sherpa-onnx-releases"
      patternLayout { artifact("v[revision]/[module]-[revision].[ext]") }
      metadataSources { artifact() }
      content { includeGroup("com.k2fsa") }
    }
  }
}

include(":app")

// Custom detekt rules are loaded into every module by the aifit.detekt plugin.
include(":detekt-rules")

include(":navigation")

include(":core:model")

include(":core:timer")

include(":core:ui")

include(":core:data")

include(":core:ai")

include(":core:catalog")

include(":core:speech")

include(":features:onboarding")

include(":features:checkin")

include(":features:workout")

include(":features:summary")

include(":features:history")

include(":features:catalog")

include(":features:settings")

include(":widget")

include(":baselineprofile")
