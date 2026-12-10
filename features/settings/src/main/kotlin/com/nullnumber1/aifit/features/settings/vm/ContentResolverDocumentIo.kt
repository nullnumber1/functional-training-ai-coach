package com.nullnumber1.aifit.features.settings.vm

import android.content.Context
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** SAF-backed [DocumentIo]: the Uri comes from the system file picker, never from a path. */
class ContentResolverDocumentIo(context: Context) : DocumentIo {
  private val resolver = context.applicationContext.contentResolver

  override suspend fun read(uri: String): String =
    withContext(Dispatchers.IO) {
      val stream = resolver.openInputStream(uri.toUri()) ?: throw IOException(OPEN_FAILED)
      stream.use { it.readBoundedText() }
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

/**
 * Reads at most one chunk past the limit, so a large file is rejected before it is held in memory.
 * Decoding happens once at the end, which also keeps multi-byte characters intact at chunk edges.
 */
internal fun InputStream.readBoundedText(limit: Int = MAX_IMPORT_BYTES): String {
  val buffer = ByteArray(BUFFER_SIZE)
  val bytes = ByteArrayOutputStream()
  var total = 0
  while (true) {
    val count = read(buffer)
    if (count < 0) break
    total += count
    if (total > limit) throw ImportDocumentTooLargeException()
    bytes.write(buffer, 0, count)
  }
  return bytes.toString(Charsets.UTF_8.name())
}

private const val BUFFER_SIZE = 8_192
