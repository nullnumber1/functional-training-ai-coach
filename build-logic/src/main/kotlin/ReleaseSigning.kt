/**
 * Release signing values shared by the app build script and `ReleaseSigningTest`. Credentials are
 * read from Gradle properties or environment variables; nothing secret is stored in the repository.
 */
object ReleaseSigning {

  const val CONFIG_NAME = "release"

  const val KEYSTORE = "WODCOACH_KEYSTORE"
  const val KEYSTORE_PASSWORD = "WODCOACH_KEYSTORE_PASSWORD"
  const val KEY_ALIAS = "WODCOACH_KEY_ALIAS"
  const val KEY_PASSWORD = "WODCOACH_KEY_PASSWORD"

  data class Credentials(
    val keystorePath: String,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
  )

  /**
   * Gradle properties take precedence over environment variables. All four values must be present:
   * a partial setup returns null, so the release variant stays unsigned instead of using the debug
   * key.
   */
  fun resolve(
    readProperty: (String) -> String?,
    readEnvironment: (String) -> String?,
  ): Credentials? {
    fun value(name: String): String? =
      readProperty(name)?.takeIf(String::isNotBlank)
        ?: readEnvironment(name)?.takeIf(String::isNotBlank)

    return value(KEYSTORE)?.let { keystorePath ->
      value(KEYSTORE_PASSWORD)?.let { storePassword ->
        value(KEY_ALIAS)?.let { keyAlias ->
          value(KEY_PASSWORD)?.let { keyPassword ->
            Credentials(keystorePath, storePassword, keyAlias, keyPassword)
          }
        }
      }
    }
  }

  /** Signing config attached to the release build type; null means the APK is unsigned. */
  fun attachedConfigName(credentials: Credentials?): String? = credentials?.let { CONFIG_NAME }
}
