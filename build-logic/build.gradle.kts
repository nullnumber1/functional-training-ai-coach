plugins {
  `kotlin-dsl`
  alias(libs.plugins.spotless)
  alias(libs.plugins.detekt)
}

dependencies {
  implementation(libs.android.gradlePlugin)
  implementation(libs.kotlin.gradlePlugin)
  implementation(libs.kotlin.serialization.gradlePlugin)
  implementation(libs.compose.compiler.gradlePlugin)
  implementation(libs.metro.gradlePlugin)
  implementation(libs.spotless.gradlePlugin)
  implementation(libs.detekt.gradlePlugin)
  implementation(libs.roborazzi.gradlePlugin)
  implementation(libs.ksp.gradlePlugin)
  implementation(libs.room.gradlePlugin)
  implementation(libs.pitest.gradlePlugin)
  testImplementation(libs.kotlin.test)
}

kotlin {
  jvmToolchain { languageVersion.set(JavaLanguageVersion.of(libs.versions.jvm.toolchain.get())) }
}

gradlePlugin {
  plugins {
    register("ktfmt") {
      id = "aifit.ktfmt"
      implementationClass = "KtfmtPlugin"
    }
    register("detekt") {
      id = "aifit.detekt"
      implementationClass = "DetektPlugin"
    }
    register("jvmLibrary") {
      id = "aifit.jvm.library"
      implementationClass = "JvmLibraryPlugin"
    }
    register("androidLibrary") {
      id = "aifit.android.library"
      implementationClass = "AndroidLibraryPlugin"
    }
    register("androidApp") {
      id = "aifit.android.app"
      implementationClass = "AndroidAppPlugin"
    }
    register("compose") {
      id = "aifit.compose"
      implementationClass = "ComposePlugin"
    }
    register("screenshot") {
      id = "aifit.screenshot"
      implementationClass = "ScreenshotPlugin"
    }
    register("feature") {
      id = "aifit.feature"
      implementationClass = "FeaturePlugin"
    }
    register("room") {
      id = "aifit.room"
      implementationClass = "RoomPlugin"
    }
    register("mutation") {
      id = "aifit.mutation"
      implementationClass = "MutationPlugin"
    }
  }
}

// build-logic is an included build: the root gate tasks delegate here (see root build.gradle.kts).
spotless {
  kotlin {
    target("src/**/*.kt")
    ktfmt(libs.versions.ktfmt.get()).googleStyle()
  }
  kotlinGradle {
    target("*.kts")
    ktfmt(libs.versions.ktfmt.get()).googleStyle()
  }
}

detekt {
  buildUponDefaultConfig.set(true)
  config.setFrom(layout.projectDirectory.file("../config/detekt/detekt.yml"))
}
