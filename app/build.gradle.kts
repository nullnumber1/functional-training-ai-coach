plugins {
  id("aifit.android.app")
  id("aifit.compose")
  id("aifit.screenshot")
  alias(libs.plugins.androidx.baselineprofile)
}

val releaseVersionName: String = providers.gradleProperty("VERSION_NAME").get()
val releaseVersionCode: Int = providers.gradleProperty("VERSION_CODE").get().toInt()
val releaseSigning =
  ReleaseSigning.resolve(
    readProperty = { providers.gradleProperty(it).orNull },
    readEnvironment = { providers.environmentVariable(it).orNull },
  )

android {
  namespace = "com.nullnumber1.aifit"
  defaultConfig {
    applicationId = "com.nullnumber1.aifit"
    versionCode = releaseVersionCode
    versionName = releaseVersionName
    // sherpa-onnx ships four ABIs (17–33 MB each): keep arm64 devices and the x86_64 emulator.
    ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
  }
  signingConfigs {
    // Debug builds use the debug keystore committed in the repository: every machine and CI
    // then produce the same signature, so a CI debug APK installs over a local debug build
    // (adb install -r) without uninstalling, which would wipe the app data and the AI key.
    // This key protects nothing and must never sign a release.
    getByName("debug") {
      storeFile = rootProject.file("config/signing/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
    releaseSigning?.let { signing ->
      create(ReleaseSigning.CONFIG_NAME) {
        // Relative keystore paths are resolved from the repository root, like the release script.
        storeFile = rootProject.file(signing.keystorePath)
        storePassword = signing.storePassword
        keyAlias = signing.keyAlias
        keyPassword = signing.keyPassword
      }
    }
  }
  buildTypes {
    debug {
      // en-XA/en-XB resources let JVM tests detect texts that bypass string resources.
      isPseudoLocalesEnabled = true
    }
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // No signing values means no config at all: the release APK is unsigned, never debug-signed.
      ReleaseSigning.attachedConfigName(releaseSigning)?.let { name ->
        signingConfig = signingConfigs.getByName(name)
      }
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
  implementation(libs.androidx.profileinstaller)
  baselineProfile(projects.baselineprofile)
  testImplementation(testFixtures(projects.core.ui))
}
