package com.nullnumber1.aifit.core.data.settings

import java.security.GeneralSecurityException

/** The sealed blob is structurally invalid and can never be decrypted. */
internal class SealedKeyCorruptedException(message: String) : GeneralSecurityException(message)

/**
 * Seam for tests: Android Keystore is unavailable under Robolectric.
 *
 * Implementations carry the IV inside the sealed bytes so the caller only has to persist one blob.
 */
internal interface KeyCipher {
  fun encrypt(plain: ByteArray): ByteArray

  /**
   * [SealedKeyCorruptedException] or `AEADBadTagException` means the blob can never be opened. Any
   * other exception signals a possibly transient failure, so the stored blob must be kept and a
   * later call may retry.
   */
  fun decrypt(sealed: ByteArray): ByteArray
}
