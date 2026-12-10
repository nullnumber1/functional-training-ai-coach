package com.nullnumber1.aifit.core.data.settings

import kotlinx.coroutines.flow.Flow

/**
 * Storage for the AI provider key. The implementation lives in Android Keystore (#25): the key
 * never reaches DataStore, logs or exports.
 */
interface AiKeyStore {
  /** Returns the stored key, or `null` when no key is present. */
  suspend fun read(): String?

  suspend fun write(key: String)

  suspend fun clear()

  /** Emits whether a key is stored. */
  val hasKey: Flow<Boolean>
}
