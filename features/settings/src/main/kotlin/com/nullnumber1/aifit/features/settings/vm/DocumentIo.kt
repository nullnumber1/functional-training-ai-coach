package com.nullnumber1.aifit.features.settings.vm

import java.io.IOException

/** Text boundary of F15: the settings screen picks the file, the port only moves UTF-8 text. */
interface DocumentIo {
  suspend fun read(uri: String): String

  suspend fun write(uri: String, text: String)
}

/** Largest import document accepted before decoding; 20 MB in decimal bytes. */
const val MAX_IMPORT_BYTES = 20_000_000

/** The selected document exceeds [MAX_IMPORT_BYTES] and must not be decoded or imported. */
class ImportDocumentTooLargeException : IOException("The imported document is too large to read")
