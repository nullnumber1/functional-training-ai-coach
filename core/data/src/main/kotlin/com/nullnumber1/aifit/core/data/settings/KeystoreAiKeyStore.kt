package com.nullnumber1.aifit.core.data.settings

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val AI_KEY_FILE = "ai_key.bin"

/**
 * Keeps the AI provider key as ciphertext in [AI_KEY_FILE] under `noBackupFilesDir`.
 *
 * Android excludes that directory from Auto Backup and device-to-device transfer, and it is not
 * part of the export bundle, so the key never leaves the device. The ciphertext is sealed by a key
 * in Android Keystore. A blob that can never be opened ([AEADBadTagException],
 * [SealedKeyCorruptedException] or [KeyPermanentlyInvalidatedException]) is deleted and reported as
 * no key. Any other [GeneralSecurityException] or [ProviderException] may be a transient failure:
 * the file and `hasKey` are left untouched so a later read can retry. The key is never logged nor
 * exposed in `toString` or exception messages.
 */
class KeystoreAiKeyStore
internal constructor(
  internal val file: File,
  private val cipher: KeyCipher,
  private val io: CoroutineDispatcher,
) : AiKeyStore {
  private val mutex = Mutex()
  private val _hasKey = MutableStateFlow(file.exists())
  override val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

  override suspend fun read(): String? = mutex.withLock {
    withContext(io) {
      if (!file.exists()) {
        _hasKey.value = false
        return@withContext null
      }
      val plain =
        try {
          cipher.decrypt(file.readBytes())
        } catch (e: GeneralSecurityException) {
          if (!isPermanentFailure(e)) return@withContext null
          if (!file.delete()) {
            throw IOException("Failed to delete the unreadable AI key file.")
          }
          _hasKey.value = false
          return@withContext null
        } catch (_: ProviderException) {
          return@withContext null
        }
      _hasKey.value = true
      String(plain, Charsets.UTF_8)
    }
  }

  private fun isPermanentFailure(failure: GeneralSecurityException): Boolean =
    failure is AEADBadTagException ||
      failure is SealedKeyCorruptedException ||
      failure is KeyPermanentlyInvalidatedException

  override suspend fun write(key: String) = mutex.withLock {
    withContext(io) {
      require(key.isNotBlank()) { "API key must not be blank." }
      val sealed = cipher.encrypt(key.toByteArray(Charsets.UTF_8))
      val temp = File(file.parentFile, ".${file.name}.tmp")
      try {
        temp.writeBytes(sealed)
        if (!temp.renameTo(file)) {
          throw IOException("Failed to store the AI key.")
        }
      } finally {
        if (temp.exists()) {
          temp.delete()
        }
      }
      _hasKey.value = true
    }
  }

  override suspend fun clear() = mutex.withLock {
    withContext(io) {
      if (file.exists() && !file.delete()) {
        throw IOException("Failed to delete the AI key file.")
      }
      _hasKey.value = false
    }
  }

  companion object {
    fun create(context: Context): KeystoreAiKeyStore =
      KeystoreAiKeyStore(
        file = File(context.noBackupFilesDir, AI_KEY_FILE),
        cipher = AndroidKeystoreCipher(),
        io = Dispatchers.IO,
      )
  }
}
