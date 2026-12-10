plugins {
  id("com.android.test")
  alias(libs.plugins.androidx.baselineprofile)
  id("aifit.ktfmt")
}

android {
  namespace = "com.nullnumber1.aifit.baselineprofile"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }
  defaultConfig {
    minSdk = 35
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }
  targetProjectPath = ":app"
}

baselineProfile {
  // The fleet has no emulator: profiles are generated on a connected physical device.
  useConnectedDevices = true
}

dependencies {
  implementation(libs.androidx.benchmark.macro.junit4)
  implementation(libs.androidx.test.junit)
  implementation(libs.androidx.uiautomator)
}
