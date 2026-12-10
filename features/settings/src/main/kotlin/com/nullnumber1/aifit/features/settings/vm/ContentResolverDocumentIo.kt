package com.nullnumber1.aifit.features.settings.vm

import android.content.Context
import androidx.core.net.toUri
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** SAF-backed [DocumentIo]: the Uri comes from the system file picker, never from a path. */
class ContentResolverDocumentIo(context: Context) : DocumentIo {
  private val resolver = context.applicationContext.contentResolver

  override suspend fun read(uri: String): String =
    withContext(Dispatchers.IO) {
      val stream = resolver.openInputStream(uri.toUri()) ?: throw IOException(OPEN_FAILED)
      stream.use { it.bufferedReader(Charsets.UTF_8).readText() }
    }

  /** Uses "wt" because providers that ignore truncation in "w" would leave a stale tail. */
  override suspend fun write(uri: String, text: String) =
    withContext(Dispatchers.IO) {
      val stream = resolver.openOutputStream(uri.toUri(), "wt") ?: throw IOException(OPEN_FAILED)
      stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

  private companion object {
    const val OPEN_FAILED = "The system provider could not open the document"
  }
}
