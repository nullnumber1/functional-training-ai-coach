import java.io.File
import java.security.MessageDigest

/**
 * Golden images must not change while screenshots are verified (#139): a verify run once copied
 * stale captures of renamed tests into `src/test/screenshots/`, and they leaked into a PR. Pure so
 * it is unit-tested directly; [ScreenshotTreeCheckTask] applies it around `verifyRoborazzi*`.
 */
object ScreenshotTreeRules {
  /** File name (relative to [dir]) to SHA-256 of its bytes; empty when [dir] does not exist. */
  fun fingerprint(dir: File): Map<String, String> =
    dir
      .walkTopDown()
      .filter { it.isFile }
      .associate { it.relativeTo(dir).invariantSeparatorsPath to sha256(it.readBytes()) }

  /** Files added, changed or removed between two fingerprints, sorted by name. */
  fun changes(before: Map<String, String>, after: Map<String, String>): List<String> =
    (before.keys + after.keys).sorted().mapNotNull { name ->
      when {
        name !in before -> "added: $name"
        name !in after -> "removed: $name"
        before[name] != after[name] -> "changed: $name"
        else -> null
      }
    }

  fun serialize(fingerprint: Map<String, String>): String =
    fingerprint.entries.sortedBy { it.key }.joinToString("") { "${it.value} ${it.key}\n" }

  fun parse(text: String): Map<String, String> =
    text
      .lines()
      .filter { it.isNotBlank() }
      .associate { line -> line.substringAfter(' ') to line.substringBefore(' ') }

  private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
