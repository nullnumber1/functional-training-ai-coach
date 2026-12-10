package com.nullnumber1.aifit.features.settings.vm

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContentResolverDocumentIoTest {
  @Test
  fun `write opens the document with truncation`() = runTest {
    val provider = Robolectric.setupContentProvider(ModeRecordingProvider::class.java, "synthetic")
    val io = ContentResolverDocumentIo(RuntimeEnvironment.getApplication())

    io.write("content://synthetic/document", "new text")

    assertEquals("wt", provider.fileMode)
    assertEquals("new text", provider.file.readText())
  }

  @Test
  fun `bounded reader accepts the limit and rejects one byte past it`() = runTest {
    assertEquals("synth", "synth".byteInputStream().readBoundedText(5))
    assertFailsWith<ImportDocumentTooLargeException> {
      "synthx".byteInputStream().readBoundedText(5)
    }
    assertEquals("€", "€".byteInputStream().readBoundedText(3))
    assertFailsWith<ImportDocumentTooLargeException> {
      "€".byteInputStream().readBoundedText(2)
    }
  }

  @Test
  fun `read refuses a document larger than the import limit`() = runTest {
    val provider = Robolectric.setupContentProvider(ModeRecordingProvider::class.java, "synthetic")
    RandomAccessFile(provider.file, "rw").use { it.setLength(20_000_001L) }
    val io = ContentResolverDocumentIo(RuntimeEnvironment.getApplication())

    val failure = runCatching { io.read("content://synthetic/document") }.exceptionOrNull()

    assertTrue(
      failure?.message?.contains("too large", ignoreCase = true) == true,
      "Expected the import size limit to reject the document, got $failure",
    )
  }
}

private class ModeRecordingProvider : ContentProvider() {
  var fileMode: String? = null
  lateinit var file: File
    private set

  override fun onCreate(): Boolean {
    file = File(requireNotNull(context).cacheDir, "document.json")
    return true
  }

  override fun query(
    uri: Uri,
    projection: Array<String>?,
    selection: String?,
    selectionArgs: Array<String>?,
    sortOrder: String?,
  ): Nothing = throw UnsupportedOperationException()

  override fun insert(uri: Uri, values: ContentValues?): Nothing =
    throw UnsupportedOperationException()

  override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Nothing =
    throw UnsupportedOperationException()

  override fun update(
    uri: Uri,
    values: ContentValues?,
    selection: String?,
    selectionArgs: Array<String>?,
  ): Nothing = throw UnsupportedOperationException()

  override fun getType(uri: Uri): Nothing = throw UnsupportedOperationException()

  override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
    fileMode = mode
    return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE)
  }
}
