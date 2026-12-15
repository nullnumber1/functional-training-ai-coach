plugins { id("aifit.android.library") }

dependencies {
  api(projects.core.model)
  implementation(libs.metro.runtime)
}

val validateCatalogI18n =
  tasks.register<Exec>("validateCatalogI18n") {
    group = "verification"
    description = "Validates the Russian catalog layer against its glossary and sources."
    workingDir = rootProject.projectDir
    commandLine("python3", "tools/catalog/i18n_validate.py")
    inputs.files(
      fileTree("src/main/assets/catalog") { include("**/*.json") },
      fileTree("${rootProject.projectDir}/tools/catalog"),
    )
  }

// AGP registers variant test tasks after configuration, so wire it lazily.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn(validateCatalogI18n) }
