import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenshotTreeRulesTest {
  @Test
  fun `added, changed and removed goldens are reported`() {
    val before = mapOf("a.png" to "1", "b.png" to "2", "c.png" to "3")
    val after = mapOf("a.png" to "1", "b.png" to "9", "checkin_dark.png" to "4")
    assertEquals(
      listOf("changed: b.png", "removed: c.png", "added: checkin_dark.png"),
      ScreenshotTreeRules.changes(before, after),
    )
  }

  @Test
  fun `an untouched directory has no changes`() {
    val same = mapOf("a.png" to "1")
    assertEquals(emptyList(), ScreenshotTreeRules.changes(same, same))
  }

  @Test
  fun `fingerprint round-trips through the record file and sees content changes`() {
    val dir = Files.createTempDirectory("goldens").toFile()
    try {
      dir.resolve("x.png").writeBytes(byteArrayOf(1, 2, 3))
      dir.resolve("sub").mkdirs()
      dir.resolve("sub/y z.png").writeBytes(byteArrayOf(4))
      val first = ScreenshotTreeRules.fingerprint(dir)
      assertEquals(setOf("x.png", "sub/y z.png"), first.keys)
      assertEquals(first, ScreenshotTreeRules.parse(ScreenshotTreeRules.serialize(first)))

      dir.resolve("x.png").writeBytes(byteArrayOf(9))
      assertEquals(
        listOf("changed: x.png"),
        ScreenshotTreeRules.changes(first, ScreenshotTreeRules.fingerprint(dir)),
      )
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun `a missing directory has an empty fingerprint`() {
    val dir = Files.createTempDirectory("goldens").toFile()
    dir.delete()
    assertEquals(emptyMap(), ScreenshotTreeRules.fingerprint(dir))
  }
}
