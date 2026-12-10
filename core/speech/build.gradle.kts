plugins { id("aifit.android.library") }

android { defaultConfig { consumerProguardFiles("consumer-rules.pro") } }

dependencies {
  api(libs.coroutines.core)
  implementation(libs.metro.runtime)
  // The GitHub release has no POM, so the AAR type is spelled out.
  implementation(variantOf(libs.sherpa.onnx) { artifactType("aar") })
  implementation(libs.bundles.ktor)
  testImplementation(libs.ktor.client.mock)
  testImplementation(libs.bundles.testing.jvm)
}
