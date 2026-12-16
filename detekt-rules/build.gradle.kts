plugins {
  alias(libs.plugins.kotlin.jvm)
  id("aifit.ktfmt")
}

// detekt supplies detekt-api on its own classloader when the plugin jar is loaded below.
dependencies {
  compileOnly(libs.detekt.api)
  testImplementation(libs.detekt.api)
  testImplementation(libs.detekt.test)
  testImplementation(libs.kotlin.test)
}

// One gate command for every module type.
tasks.register("testDebugUnitTest") {
  group = "verification"
  description = "JVM alias for the detekt rule tests."
  dependsOn("test")
}
