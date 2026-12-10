plugins {
  id("aifit.android.app")
  id("aifit.compose")
  id("aifit.screenshot")
}

android {
  namespace = "com.nullnumber1.aifit"
  defaultConfig {
    applicationId = "com.nullnumber1.aifit"
    versionCode = 1
    versionName = "0.1.0"
    // sherpa-onnx ships four ABIs (17–33 MB each): keep arm64 devices and the x86_64 emulator.
    ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
  }
  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
}

dependencies {
  implementation(projects.navigation)
  implementation(projects.core.model)
  implementation(projects.core.ui)
  implementation(projects.core.data)
  implementation(projects.core.ai)
  implementation(projects.core.catalog)
  implementation(projects.core.timer)
  implementation(projects.core.speech)
  implementation(projects.features.onboarding)
  implementation(projects.features.checkin)
  implementation(projects.features.workout)
  implementation(projects.features.summary)
  implementation(projects.features.history)
  implementation(projects.features.catalog)
  implementation(projects.features.settings)
  implementation(projects.widget)
  implementation(libs.metro.runtime)
  implementation(libs.lifecycle.viewmodel.navigation3)
}
