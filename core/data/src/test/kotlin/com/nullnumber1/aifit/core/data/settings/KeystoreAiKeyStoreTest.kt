package com.nullnumber1.aifit.core.data.settings

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class KeystoreAiKeyStoreTest {
  @get:Rule val tmpFolder = TemporaryFolder()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val dispatcher = UnconfinedTestDispatcher()

  /** Reversible XOR with an injectable failure so tests can model Keystore errors. */
  private class FakeCipher : KeyCipher {
    var failure: Exception? = null
    private val mask = byteArrayOf(0x5a.toByte(), 0xa5.toByte(), 0x3c.toByte(), 0xc3.toByte())

    override fun encrypt(plain: ByteArray): ByteArray = xor(plain)

    override fun decrypt(sealed: ByteArray): ByteArray {
      failure?.let { throw it }
      return xor(sealed)
    }

    private fun xor(input: ByteArray): ByteArray =
      input
        .mapIndexed { index, byte -> (byte.toInt() xor mask[index % mask.size].toInt()).toByte() }
        .toByteArray()
  }

  private fun store(file: File, cipher: KeyCipher = FakeCipher()) =
    KeystoreAiKeyStore(file, cipher, dispatcher)

  @Test
  fun `write read and clear keep the file and hasKey in sync`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val store = store(file)

      assertFalse(store.hasKey.value)
      assertNull(store.read())
      assertFalse(file.exists())

      store.write(SYNTHETIC_KEY)
      assertTrue(store.hasKey.value)
      assertTrue(file.exists())
      assertEquals(SYNTHETIC_KEY, store.read())
      assertTrue(store.hasKey.value)

      store.clear()
      assertFalse(store.hasKey.value)
      assertFalse(file.exists())
      assertNull(store.read())
    }

  @Test
  fun `hasKey starts from the existing file`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      store(file).write(SYNTHETIC_KEY)

      val reopened = store(file)

      assertTrue(reopened.hasKey.value)
      assertEquals(SYNTHETIC_KEY, reopened.read())
    }

  @Test
  fun `bad authentication tag is permanent and the file is deleted`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      cipher.failure = AEADBadTagException("synthetic bad tag")

      assertNull(store.read())
      assertFalse(file.exists())
      assertFalse(store.hasKey.value)
    }

  @Test
  fun `truncated blob is permanent and the file is deleted`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      cipher.failure = SealedKeyCorruptedException("Sealed AI key is truncated.")

      assertNull(store.read())
      assertFalse(file.exists())
      assertFalse(store.hasKey.value)
    }

  @Test
  fun `permanently invalidated Keystore key deletes the file`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      cipher.failure = KeyPermanentlyInvalidatedException("synthetic invalidated key")

      assertNull(store.read())
      assertFalse(file.exists())
      assertFalse(store.hasKey.value)
    }

  @Test
  fun `Keystore exception keeps the file and a later read retries`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      val sealed = file.readBytes()
      cipher.failure = KeyStoreException("synthetic transient keystore failure")

      assertNull(store.read())
      assertTrue(file.exists())
      assertContentEquals(sealed, file.readBytes())
      assertTrue(store.hasKey.value)

      cipher.failure = null
      assertEquals(SYNTHETIC_KEY, store.read())
      assertTrue(store.hasKey.value)
    }

  @Test
  fun `invalid key exception keeps the file and hasKey`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      val sealed = file.readBytes()
      cipher.failure = InvalidKeyException("synthetic invalid key")

      assertNull(store.read())
      assertTrue(file.exists())
      assertContentEquals(sealed, file.readBytes())
      assertTrue(store.hasKey.value)
    }

  @Test
  fun `provider exception keeps the file and hasKey`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      val sealed = file.readBytes()
      cipher.failure = ProviderException("synthetic provider failure")

      assertNull(store.read())
      assertTrue(file.exists())
      assertContentEquals(sealed, file.readBytes())
      assertTrue(store.hasKey.value)
    }

  @Test
  fun `cancellation is not swallowed`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      val sealed = file.readBytes()
      cipher.failure = CancellationException("synthetic cancellation")

      assertFailsWith<CancellationException> { store.read() }
      assertTrue(file.exists())
      assertContentEquals(sealed, file.readBytes())
      assertTrue(store.hasKey.value)
    }

  @Test
  fun `failure to delete a permanently unreadable file is reported and key state is kept`() =
    runTest(dispatcher) {
      val file =
        object : File(tmpFolder.root, AI_KEY_FILE) {
          override fun delete(): Boolean = false
        }
      val cipher = FakeCipher()
      val store = store(file, cipher)
      store.write(SYNTHETIC_KEY)
      cipher.failure = AEADBadTagException("synthetic bad tag")

      assertFailsWith<IOException> { store.read() }
      assertTrue(file.exists())
      assertTrue(store.hasKey.value)
    }

  @Test
  fun `blank keys are rejected without touching the file`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val store = store(file)

      for (blank in listOf("", " ", "\t\n ")) {
        assertFailsWith<IllegalArgumentException> { store.write(blank) }
      }

      assertFalse(file.exists())
      assertFalse(store.hasKey.value)
    }

  @Test
  fun `stored bytes do not contain the key in plain text`() =
    runTest(dispatcher) {
      val file = File(tmpFolder.root, AI_KEY_FILE)
      val store = store(file)
      store.write(SYNTHETIC_KEY)

      val stored = file.readBytes()
      assertTrue(stored.isNotEmpty())
      assertFalse(stored.containsSequence(SYNTHETIC_KEY.toByteArray(Charsets.UTF_8)))
    }

  @Test
  fun `create uses the fixed name inside noBackupFilesDir`() {
    val store = KeystoreAiKeyStore.create(context)

    assertEquals(AI_KEY_FILE, store.file.name)
    assertEquals(File(context.noBackupFilesDir, AI_KEY_FILE).absolutePath, store.file.absolutePath)
    val parent = checkNotNull(store.file.parentFile)
    assertTrue(parent.absolutePath.startsWith(context.noBackupFilesDir.absolutePath))
  }

  private fun ByteArray.containsSequence(other: ByteArray): Boolean =
    (0..size - other.size).any { offset ->
      other.indices.all { index -> this[offset + index] == other[index] }
    }

  private companion object {
    const val SYNTHETIC_KEY = "sk-synthetic-keystore-key"
  }
}
