plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.library) apply false
  alias(libs.plugins.kotlin.jvm) apply false
  alias(libs.plugins.ksp) apply false
  id("aifit.ktfmt")
}

tasks.wrapper { distributionType = Wrapper.DistributionType.BIN }

// Gate coverage for the included build-logic (it is not a subproject).
val buildLogic = gradle.includedBuild("build-logic")

tasks.named("ktfmtCheck") { dependsOn(buildLogic.task(":spotlessCheck")) }

tasks.named("ktfmtFormat") { dependsOn(buildLogic.task(":spotlessApply")) }

val repoGuardCheck =
  tasks.register<RepoGuardCheckTask>("repoGuardCheck") {
    group = "verification"
    description = "Secrets and files over 1 MiB in the change; detekt/Lint baselines in the tree."
    baseRef.set(providers.gradleProperty("aifit.diffBase").orElse("origin/main"))
    repository.set(layout.projectDirectory)
  }

val codeRulesCheck =
  tasks.register<CodeRulesCheckTask>("codeRulesCheck") {
    group = "verification"
    description = "Code rules in build-logic sources and root Gradle scripts."
    productionSources.from(
      fileTree("build-logic/src/main") { include("**/*.kt") },
      files(
        "build.gradle.kts",
        "settings.gradle.kts",
        "build-logic/settings.gradle.kts",
        "build-logic/build.gradle.kts",
      ),
    )
    testSources.from(fileTree("build-logic/src/test") { include("**/*.kt") })
    report.set(layout.buildDirectory.file("reports/codeRules.txt"))
  }

val unicodeMarkupCheck =
  tasks.register<UnicodeMarkupCheckTask>("unicodeMarkupCheck") {
    group = "verification"
    description = "Unicode markup in visible UI text of production Kotlin and string resources."
    sources.from(
      fileTree(".") {
        include("**/src/main/kotlin/**/*.kt")
        exclude("build-logic/**", "**/build/**", "**/.gradle/**")
      },
    )
    resources.from(
      fileTree(".") {
        include("**/src/main/res/values*/strings*.xml")
        exclude("build-logic/**", "**/build/**", "**/.gradle/**")
      },
    )
    report.set(layout.buildDirectory.file("reports/unicodeMarkup.txt"))
  }

val uiLiteralCheck =
  tasks.register<UiLiteralCheckTask>("uiLiteralCheck") {
    group = "verification"
    description = "Literal UI text in production Kotlin; use stringResource."
    sources.from(
      fileTree(".") {
        include("**/src/main/kotlin/**/*.kt")
        exclude("build-logic/**", "**/build/**", "**/.gradle/**")
      },
    )
    report.set(layout.buildDirectory.file("reports/uiLiterals.txt"))
  }

val fadeEdgeCoverageCheck =
  tasks.register<FadeEdgeCoverageCheckTask>("fadeEdgeCoverageCheck") {
    group = "verification"
    description = "Every fadeOverflowToBackground call site has a layout test in the covered list."
    sources.from(
      fileTree(".") {
        include("**/src/main/**/*.kt")
        exclude("build-logic/**", "**/build/**", "**/.gradle/**")
      },
    )
    tests.from(
      fileTree(".") {
        include("**/src/test/**/*.kt")
        exclude("build-logic/**", "**/build/**", "**/.gradle/**")
      },
    )
    report.set(layout.buildDirectory.file("reports/fadeEdgeCoverage.txt"))
  }

val checkPlurals =
  tasks.register<Exec>("checkPlurals") {
    group = "verification"
    description = "Russian plurals have one/few/many/other and matching placeholders."
    workingDir = layout.projectDirectory.asFile
    commandLine("python3", "tools/check_plurals.py")
  }

val sheetInsetCoverageCheck =
  tasks.register<Exec>("sheetInsetCoverageCheck") {
    group = "verification"
    description = "Every AppModalBottomSheet call site has a navigation-bar test or an exception."
    workingDir = layout.projectDirectory.asFile
    commandLine("python3", "tools/check_sheet_inset_coverage.py")
  }

tasks.register("detekt") {
  group = "verification"
  dependsOn(
    buildLogic.task(":detekt"),
    repoGuardCheck,
    codeRulesCheck,
    unicodeMarkupCheck,
    uiLiteralCheck,
    fadeEdgeCoverageCheck,
    checkPlurals,
    sheetInsetCoverageCheck,
  )
}

tasks.register("testDebugUnitTest") {
  group = "verification"
  dependsOn(buildLogic.task(":test"))
}

val checkGoldenLocales =
  tasks.register<Exec>("checkGoldenLocales") {
    group = "verification"
    description = "Fails when a localized golden screenshot matches its en twin byte-for-byte."
    commandLine("python3", "tools/check_golden_locales.py")
    workingDir(layout.projectDirectory)
  }

val testGoldenLocales =
  tasks.register<Exec>("testGoldenLocales") {
    group = "verification"
    description = "Runs the Python unit tests for the golden locale checker."
    commandLine("python3", "-m", "unittest", "tools.test_check_golden_locales")
    workingDir(layout.projectDirectory)
  }

val testPlurals =
  tasks.register<Exec>("testPlurals") {
    group = "verification"
    description = "Runs the Python unit tests for the plurals checker."
    commandLine("python3", "-m", "unittest", "tools.test_check_plurals")
    workingDir(layout.projectDirectory)
  }

val testSheetInsetCoverage =
  tasks.register<Exec>("testSheetInsetCoverage") {
    group = "verification"
    description = "Runs the Python unit tests for the sheet inset coverage checker."
    commandLine("python3", "-m", "unittest", "tools.test_check_sheet_inset_coverage")
    workingDir(layout.projectDirectory)
  }

val testAcceptanceBaseline =
  tasks.register<Exec>("testAcceptanceBaseline") {
    group = "verification"
    description = "Runs the Python unit tests for the acceptance baseline script."
    commandLine("python3", "-m", "unittest", "tools.test_acceptance_baseline")
    workingDir(layout.projectDirectory)
  }

// CI and the pre-merge gate both run `detekt`, not `check`.
tasks.named("detekt") {
  dependsOn(
    checkGoldenLocales,
    testGoldenLocales,
    testPlurals,
    testSheetInsetCoverage,
    testAcceptanceBaseline,
  )
}

tasks.named("check") { dependsOn(checkGoldenLocales, testGoldenLocales, testPlurals) }
