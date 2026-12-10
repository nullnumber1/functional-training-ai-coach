import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReleaseSigningTest {

  private val names =
    listOf(
      ReleaseSigning.KEYSTORE,
      ReleaseSigning.KEYSTORE_PASSWORD,
      ReleaseSigning.KEY_ALIAS,
      ReleaseSigning.KEY_PASSWORD,
    )

  private val complete =
    mapOf(
      ReleaseSigning.KEYSTORE to "release.jks",
      ReleaseSigning.KEYSTORE_PASSWORD to "store-secret",
      ReleaseSigning.KEY_ALIAS to "release-key",
      ReleaseSigning.KEY_PASSWORD to "key-secret",
    )

  private fun resolve(
    properties: Map<String, String>,
    environment: Map<String, String> = emptyMap(),
  ) =
    ReleaseSigning.resolve(
      readProperty = { properties[it] },
      readEnvironment = { environment[it] },
    )

  @Test
  fun `missing signing properties leave the release variant unsigned`() {
    val credentials = resolve(emptyMap(), emptyMap())
    assertNull(credentials)
    assertNull(ReleaseSigning.attachedConfigName(credentials))
  }

  @Test
  fun `any missing signing property leaves the release variant unsigned`() {
    names.forEach { missing ->
      val credentials = resolve(complete - missing)
      assertNull(credentials, missing)
      assertNull(ReleaseSigning.attachedConfigName(credentials), missing)
    }
  }

  @Test
  fun `blank values do not count as a signing setup`() {
    names.forEach { blank ->
      val credentials = resolve(complete + (blank to "  "))
      assertNull(credentials, blank)
    }
  }

  @Test
  fun `complete signing properties select the release config`() {
    val credentials = resolve(complete)
    assertEquals(
      ReleaseSigning.Credentials("release.jks", "store-secret", "release-key", "key-secret"),
      credentials,
    )
    assertEquals(ReleaseSigning.CONFIG_NAME, ReleaseSigning.attachedConfigName(credentials))
  }

  @Test
  fun `environment variables are used when properties are absent`() {
    val credentials = resolve(emptyMap(), complete)
    assertEquals(
      ReleaseSigning.Credentials("release.jks", "store-secret", "release-key", "key-secret"),
      credentials,
    )
    assertEquals(ReleaseSigning.CONFIG_NAME, ReleaseSigning.attachedConfigName(credentials))
  }

  @Test
  fun `a gradle property overrides the matching environment variable`() {
    val environment = complete + (ReleaseSigning.KEY_ALIAS to "other-key")
    val credentials = resolve(complete, environment)
    assertEquals("release-key", credentials?.keyAlias)
  }
}
