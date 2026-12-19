import kotlin.test.Test
import kotlin.test.assertEquals

class RepoGuardRulesTest {

  // Fixtures are assembled at run time so this file never contains a token-shaped literal itself.
  private fun fake(prefix: String, length: Int, char: Char = 'A') =
    prefix + char.toString().repeat(length)

  @Test
  fun `token-shaped secrets in added lines are caught`() {
    val lines =
      listOf(
        "-----BEGIN " + "RSA PRIVATE KEY-----",
        "val k = \"" + fake("AKIA", 16) + "\"",
        fake("sk-" + "ant-", 24, 'x'),
        fake("sk-", 40, 'x'),
        fake("gh" + "p_", 36, 'x'),
        fake("AI" + "za", 35, 'x'),
        fake("xo" + "xb-", 12, '1'),
      )
    val found = RepoGuardRules.secrets(lines.map { "f.kt" to it })
    assertEquals(lines.size, found.size, found.joinToString())
  }

  @Test
  fun `ordinary code and short test keys are not secrets`() {
    val lines = listOf("val apiKey = \"test-key\"", "val sk = \"sk-short\"", "// AKIA is a prefix")
    assertEquals(emptyList(), RepoGuardRules.secrets(lines.map { "f.kt" to it }))
  }

  @Test
  fun `added lines are attributed to their file`() {
    val diff =
      """
      diff --git a/a.kt b/a.kt
      index 111..222 100644
      --- a/a.kt
      +++ b/a.kt
      @@ -0,0 +1 @@
      +one
      diff --git a/b.kt b/b.kt
      index 333..444 100644
      --- a/b.kt
      +++ b/b.kt
      @@ -1 +1,2 @@
      -removed
      +two
      """
        .trimIndent()
    assertEquals(listOf("a.kt" to "one", "b.kt" to "two"), RepoGuardRules.addedLines(diff))
  }

  @Test
  fun `a plus-prefixed added line is not mistaken for a diff header`() {
    val token = fake("AKIA", 16)
    val diff =
      """
      diff --git a/a.kt b/a.kt
      index 111..222 100644
      --- a/a.kt
      +++ b/a.kt
      @@ -0,0 +1,3 @@
      +val a = 1
      +++ $token
      +val b = 2
      """
        .trimIndent()
    val lines = RepoGuardRules.addedLines(diff)
    assertEquals(
      listOf("a.kt" to "val a = 1", "a.kt" to "++ $token", "a.kt" to "val b = 2"),
      lines,
    )
    assertEquals(1, RepoGuardRules.secrets(lines).size)
  }

  @Test
  fun `quoted diff headers use the path from the plus line`() {
    val diff =
      """
      diff --git "a/docs/my file.md" "b/docs/my file.md"
      index 111..222 100644
      --- "a/docs/my file.md"
      +++ "b/docs/my file.md"
      @@ -0,0 +1 @@
      +one
      diff --git "a/docs/my \"quoted\" file.md" "b/docs/my \"quoted\" file.md"
      index 111..222 100644
      --- "a/docs/my \"quoted\" file.md"
      +++ "b/docs/my \"quoted\" file.md"
      @@ -0,0 +1 @@
      +two
      diff --git a/docs/my space.md b/docs/my space.md
      index 111..222 100644
      --- a/docs/my space.md
      +++ b/docs/my space.md${'\t'}
      @@ -0,0 +1 @@
      +three
      """
        .trimIndent()
    assertEquals(
      listOf(
        "docs/my file.md" to "one",
        "docs/my \"quoted\" file.md" to "two",
        "docs/my space.md" to "three",
      ),
      RepoGuardRules.addedLines(diff),
    )
  }

  @Test
  fun `a deleted file with a quoted header has no path from dev null`() {
    val diff =
      """
      diff --git "a/docs/my file.md" "b/docs/my file.md"
      index 111..222 100644
      --- "a/docs/my file.md"
      +++ /dev/null
      @@ -1 +0,0 @@
      -old
      """
        .trimIndent()
    assertEquals(emptyList(), RepoGuardRules.addedLines(diff))
  }

  @Test
  fun `large files and secret-bearing names are caught`() {
    val limit = RepoGuardRules.MAX_FILE_BYTES
    val found =
      RepoGuardRules.changedFiles(
        mapOf(
          "assets/big.jpg" to limit + 1,
          "assets/ok.jpg" to limit,
          "local.properties" to 10,
          "app/release.jks" to 10,
          ".env" to 10,
          "src/Env.kt" to 10,
        ),
      )
    assertEquals(
      listOf("assets/big.jpg", "local.properties", "app/release.jks", ".env"),
      found.map { it.substringBefore(" — ") },
    )
  }

  @Test
  fun `only the shared debug keystore is allowed`() {
    val found =
      RepoGuardRules.changedFiles(
        mapOf(
          "config/signing/debug.keystore" to 10,
          "config/signing/debug.keystore.sha256" to 64,
          "config/signing/release.keystore" to 10,
          "app/debug.keystore" to 10,
        ),
      )
    assertEquals(
      listOf("config/signing/release.keystore", "app/debug.keystore"),
      found.map { it.substringBefore(" — ") },
    )
  }

  @Test
  fun `baseline files are caught`() {
    val found =
      RepoGuardRules.baselines(
        listOf(
          "app/lint-baseline.xml",
          "config/detekt/baseline.xml",
          "core/detekt-baseline.xml",
          "app/src/main/res/values/strings.xml",
        ),
      )
    assertEquals(3, found.size, found.joinToString())
  }

  @Test
  fun `baseline setup in build logic and Gradle scripts is caught`() {
    val name = "base" + "line"
    val forms =
      listOf(
        "$name = file(\"config.xml\")",
        "$name(file(\"config.xml\"))",
        "$name.set(file(\"config.xml\"))",
      )
    val paths =
      listOf(
        "build-logic/build.gradle.kts",
        "config/detekt/detekt.yml",
        "feature/build.gradle.kts",
        "feature/src/main/kotlin/Config.kt",
      )
    val found =
      RepoGuardRules.baselineConfiguration(paths.flatMap { path -> forms.map { path to it } })
    assertEquals(9, found.size, found.joinToString())
    assertEquals(
      listOf(
        "build-logic/build.gradle.kts",
        "config/detekt/detekt.yml",
        "feature/build.gradle.kts",
      ),
      found.map { it.substringBefore(" — ") }.distinct(),
    )
    assertEquals(
      emptyList(),
      RepoGuardRules.baselineConfiguration(
        listOf(
          "config/detekt/detekt.yml" to "$name.xml",
          "feature/src/main/kotlin/Config.kt" to forms.first(),
        ),
      ),
    )
  }
}
