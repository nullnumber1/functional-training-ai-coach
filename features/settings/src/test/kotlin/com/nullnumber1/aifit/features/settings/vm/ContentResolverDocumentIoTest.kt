package com.nullnumber1.aifit.features.settings.vm

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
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
