package com.nullnumber1.aifit.core.data.settings

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.Key
import java.security.KeyStore
import java.security.Provider
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val KEY_ALIAS = "aifit_ai_key"

internal fun requireSecretKey(key: Key?): SecretKey =
  key as? SecretKey ?: throw GeneralSecurityException("Android Keystore returned no AES key.")

/**
 * AES/GCM with a 256-bit key in AndroidKeyStore and a 12-byte IV prefixed to the ciphertext.
 *
 * Randomized encryption stays enabled: Keystore generates the IV on `init`, and a caller-provided
 * IV is rejected. The generated IV is read back and stored with the ciphertext. [provider] is a
 * test seam; production uses the platform providers.
 */
internal open class AndroidKeystoreCipher(
  private val alias: String = KEY_ALIAS,
  private val provider: Provider? = null,
) : KeyCipher {
  override fun encrypt(plain: ByteArray): ByteArray {
    val cipher = newCipher()
    cipher.init(Cipher.ENCRYPT_MODE, key())
    val iv = cipher.iv
    if (iv.size != IV_LENGTH_BYTES) {
      throw GeneralSecurityException("Keystore returned an IV of unexpected length.")
    }
    return iv + cipher.doFinal(plain)
  }

  override fun decrypt(sealed: ByteArray): ByteArray {
    if (sealed.size <= IV_LENGTH_BYTES) {
      throw SealedKeyCorruptedException("Sealed AI key is truncated.")
    }
    val cipher = newCipher()
    cipher.init(
      Cipher.DECRYPT_MODE,
      key(),
      GCMParameterSpec(AUTH_TAG_LENGTH_BITS, sealed.copyOfRange(0, IV_LENGTH_BYTES)),
    )
    return cipher.doFinal(sealed.copyOfRange(IV_LENGTH_BYTES, sealed.size))
  }

  private fun newCipher(): Cipher =
    if (provider == null) {
      Cipher.getInstance(TRANSFORMATION)
    } else {
      Cipher.getInstance(TRANSFORMATION, provider)
    }

  /** Generates the Keystore key on first use; a lost key is replaced, so old blobs fail to open. */
  protected open fun key(): SecretKey {
    val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (store.getKey(alias, null) as? SecretKey)?.let {
      return it
    }

    val spec =
      KeyGenParameterSpec.Builder(
          alias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(KEY_SIZE_BITS)
        .build()
    KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
      init(spec)
      generateKey()
    }
    // Reload: the instance obtained before generation does not see the new key.
    val refreshed = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    return requireSecretKey(refreshed.getKey(alias, null))
  }

  private companion object {
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val KEY_SIZE_BITS = 256
    const val IV_LENGTH_BYTES = 12
    const val AUTH_TAG_LENGTH_BITS = 128
  }
}
