plugins { id("aifit.feature") }

android {
  buildTypes {
    // en-XA resources let the detail layout-invariants matrix use long pseudo-locale text in its
    // third locale instead of repeating the English strings.
    debug { isPseudoLocalesEnabled = true }
  }
}

dependencies {
  implementation(projects.core.data)
  testImplementation(testFixtures(projects.core.ui))
}
