package com.nullnumber1.aifit

import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The debug key is committed so every machine signs debug builds identically. These checks keep the
 * keystore and the expected certificate digest in sync with what CI verifies.
 */
class DebugSigningTest {

  private val repositoryRoot: File =
    generateSequence(File("").absoluteFile) { it.parentFile }
      .firstOrNull { File(it, "settings.gradle.kts").isFile }
      ?: error("repository root not found from ${File("").absolutePath}")

  private val expectedDigest: String
    get() =
      File(repositoryRoot, EXPECTED_DIGEST).readText().lowercase().filterNot {
        it == ':' || it.isWhitespace()
      }

  @Test
  fun `debug keystore certificate matches the expected digest`() {
    val (_, certificate) = load()
    val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded).hex()

    assertEquals(expectedDigest, digest)
  }

  @Test
  fun `debug keystore is the shared android debug key`() {
    val (keystore, certificate) = load()

    assertEquals("CN=Android Debug,O=Android,C=US", certificate.subjectX500Principal.name)
    assertTrue(keystore.containsAlias(ALIAS))
    assertNotNull(keystore.getKey(ALIAS, PASSWORD.toCharArray()) as? PrivateKey)
    val validityDays = (certificate.notAfter.time - certificate.notBefore.time) / MILLIS_PER_DAY
    assertTrue(validityDays >= THIRTY_YEARS_IN_DAYS, "validity is $validityDays days")
  }

  private fun load(): Pair<KeyStore, X509Certificate> {
    val keystore = KeyStore.getInstance("PKCS12")
    File(repositoryRoot, KEYSTORE).inputStream().use { keystore.load(it, PASSWORD.toCharArray()) }
    val certificate = keystore.getCertificate(ALIAS) as X509Certificate
    return keystore to certificate
  }

  private fun ByteArray.hex(): String =
    joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

  private companion object {
    const val KEYSTORE = "config/signing/debug.keystore"
    const val EXPECTED_DIGEST = "config/signing/debug.keystore.sha256"
    const val ALIAS = "androiddebugkey"
    const val PASSWORD = "android"
    const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    const val THIRTY_YEARS_IN_DAYS = 30L * 365
  }
}
