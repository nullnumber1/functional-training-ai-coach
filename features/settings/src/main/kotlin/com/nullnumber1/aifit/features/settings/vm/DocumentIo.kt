package com.nullnumber1.aifit.features.settings.vm

/** Text boundary of F15: the settings screen picks the file, the port only moves UTF-8 text. */
interface DocumentIo {
  suspend fun read(uri: String): String

  suspend fun write(uri: String, text: String)
}
