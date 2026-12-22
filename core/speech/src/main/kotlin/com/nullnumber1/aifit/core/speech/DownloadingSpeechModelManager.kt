package com.nullnumber1.aifit.core.speech

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val BUFFER_BYTES = 64 * 1024
private const val PROGRESS_STEP_BYTES = 256 * 1024
private const val BYTE_MASK = 0xff

/**
 * Safety buffer on top of the download; the install itself is a rename and needs no extra bytes.
 */
private const val INSTALL_MARGIN_BYTES = 50L * 1024 * 1024

private class NetworkProblem : IOException("speech model request failed")

private class StorageProblem(message: String) : IOException(message)

/** A handled failure has already published its state; stop processing the remaining files. */
private class AbortDownload : Exception()

/**
 * Downloads the model file by file into `speech/<id>.tmp`, then promotes that directory to
 * `speech/<id>`. Verified files and in-flight `.part` files survive errors and cancellation so the
 * next [download] resumes instead of starting over.
 */
internal open class DownloadingSpeechModelManager(
  private val model: SpeechModel,
  private val filesDir: File,
  private val client: HttpClient,
  private val io: CoroutineDispatcher,
  private val freeSpace: FreeSpace,
) : SpeechModelManager {
  private var verifiedBytes = 0L
  private val mutableState = MutableStateFlow(initialState())
  override val state: StateFlow<SpeechModelState> = mutableState.asStateFlow()
  private val mutex = Mutex()

  private val installedDir: File
    get() = File(File(filesDir, "speech"), model.id)

  private val temporaryDir: File
    get() = File(File(filesDir, "speech"), "${model.id}.tmp")

  private fun initialState(): SpeechModelState {
    val files = model.files.map { File(installedDir, it.name) }
    if (files.all { it.isFile }) return SpeechModelState.Ready(files.sumOf { it.length() })
    // Cheap size-only estimate: hashing belongs to download(), which runs on the IO dispatcher.
    verifiedBytes =
      model.files.sumOf { file ->
        val staged = File(temporaryDir, file.name)
        if (staged.isFile && staged.length() == file.bytes) file.bytes else 0L
      }
    return SpeechModelState.NotInstalled(remainingBytes())
  }

  override suspend fun download() {
    mutex.withLock {
      if (
        mutableState.value is SpeechModelState.Ready ||
          mutableState.value is SpeechModelState.Downloading ||
          mutableState.value is SpeechModelState.Installing
      ) {
        return@withLock
      }
      // The wait is over; the check of the files on disk may take seconds before the first request.
      mutableState.update { state ->
        if (state is SpeechModelState.WaitingForConnection) {
          SpeechModelState.Downloading(model.totalBytes - state.downloadBytes, model.totalBytes)
        } else {
          state
        }
      }
      try {
        withContext(io) { fetchAndInstall() }
      } catch (cancelled: CancellationException) {
        // Cancellation must not leave the state in Installing; keep every resumable artifact.
        mutableState.value = SpeechModelState.NotInstalled(remainingBytes())
        throw cancelled
      } catch (_: Exception) {
        // A file-system bug must not leave the manager stuck in Installing.
        try {
          withContext(NonCancellable + io) {
            temporaryDir.deleteRecursively()
            verifiedBytes = 0L
          }
        } finally {
          fail(SpeechModelFailure.Storage)
        }
      }
    }
  }

  override fun waitForConnection() {
    mutableState.update { state ->
      when (state) {
        is SpeechModelState.NotInstalled ->
          SpeechModelState.WaitingForConnection(state.downloadBytes)
        is SpeechModelState.Failed -> SpeechModelState.WaitingForConnection(state.downloadBytes)
        else -> state
      }
    }
  }

  override fun stopWaiting() {
    mutableState.update { state ->
      if (state is SpeechModelState.WaitingForConnection) {
        SpeechModelState.NotInstalled(state.downloadBytes)
      } else {
        state
      }
    }
  }

  private suspend fun fetchAndInstall() {
    if (!temporaryDir.isDirectory && !temporaryDir.mkdirs()) {
      fail(SpeechModelFailure.Storage)
      return
    }
    verifiedBytes = verifiedFromDisk()
    // No request is made unless the whole remaining download and the install step fit. The check is
    // repeated before every file because earlier files consume space as they are promoted.
    var proceed = hasRoomForRemaining()
    var completed = 0L
    try {
      for (file in model.files) {
        currentCoroutineContext().ensureActive()
        if (!proceed) continue
        if (isVerified(file)) {
          completed += file.bytes
        } else {
          proceed = hasRoomForRemaining()
          if (proceed) {
            completed += downloadFile(file, completed)
            verifiedBytes = completed
            mutableState.value = SpeechModelState.Downloading(completed, model.totalBytes)
          }
        }
      }
    } catch (_: AbortDownload) {
      proceed = false
    }
    if (proceed) installFiles()
  }

  /** Returns the bytes contributed to [completed]; a handled failure aborts the whole download. */
  private suspend fun downloadFile(file: SpeechModelFile, completed: Long): Long {
    val part = File(temporaryDir, "${file.name}.part")
    val offset = preparePart(part, file)
    val digest = MessageDigest.getInstance("SHA-256")
    if (offset > 0L) hashPart(part, digest)
    val progress =
      ProgressReporter(completed, offset) { value ->
        mutableState.value = SpeechModelState.Downloading(value, model.totalBytes)
      }
    streamFile(file, part, digest, progress)
    val downloaded = progress.bytes
    progress.finish()
    if (
      downloaded != file.bytes || !digest.digest().toHex().equals(file.sha256, ignoreCase = true)
    ) {
      part.delete()
      fail(SpeechModelFailure.Checksum)
      throw AbortDownload()
    }
    if (!promote(part, file.name)) throw AbortDownload()
    return file.bytes
  }

  private fun preparePart(part: File, file: SpeechModelFile): Long {
    val size = if (part.isFile) part.length() else 0L
    return when {
      size in 1 until file.bytes -> size
      size == 0L -> 0L
      part.delete() -> 0L
      else -> {
        fail(SpeechModelFailure.Storage)
        throw AbortDownload()
      }
    }
  }

  private fun hashPart(part: File, digest: MessageDigest) {
    try {
      FileInputStream(part).use { stream -> hashStream(stream, digest) }
    } catch (_: IOException) {
      fail(SpeechModelFailure.Storage)
      throw AbortDownload()
    }
  }

  private fun hashStream(stream: FileInputStream, digest: MessageDigest) {
    val buffer = ByteArray(BUFFER_BYTES)
    while (true) {
      val count = stream.read(buffer)
      if (count <= 0) break
      digest.update(buffer, 0, count)
    }
  }

  private suspend fun streamFile(
    file: SpeechModelFile,
    part: File,
    digest: MessageDigest,
    progress: ProgressReporter,
  ) {
    try {
      client
        .prepareGet(model.baseUrl + file.name) {
          if (progress.bytes > 0L) header(HttpHeaders.Range, "bytes=${progress.bytes}-")
        }
        .execute { response ->
          val partial = response.status == HttpStatusCode.PartialContent
          if (!response.status.isSuccess() && !partial) throw NetworkProblem()
          val append = partial && progress.bytes > 0L
          if (!append && progress.bytes > 0L) {
            progress.restart()
            digest.reset()
          }
          writePart(part, append, response.bodyAsChannel(), digest, progress)
        }
    } catch (error: IOException) {
      fail(if (error is StorageProblem) SpeechModelFailure.Storage else SpeechModelFailure.Network)
      throw AbortDownload()
    }
  }

  private suspend fun writePart(
    part: File,
    append: Boolean,
    channel: ByteReadChannel,
    digest: MessageDigest,
    progress: ProgressReporter,
  ) {
    openPart(part, append).use { output ->
      val buffer = ByteArray(BUFFER_BYTES)
      while (true) {
        currentCoroutineContext().ensureActive()
        val count = readChunk(channel, buffer)
        if (count <= 0) break
        writeChunk(output, buffer, count, part)
        digest.update(buffer, 0, count)
        progress.add(count)
      }
    }
    checkClosed(channel)
  }

  private fun openPart(part: File, append: Boolean): FileOutputStream =
    try {
      FileOutputStream(part, append)
    } catch (_: IOException) {
      throw StorageProblem("cannot open ${part.path}")
    }

  private suspend fun readChunk(channel: ByteReadChannel, buffer: ByteArray): Int =
    try {
      channel.readAvailable(buffer)
    } catch (_: IOException) {
      throw NetworkProblem()
    }

  private fun writeChunk(output: FileOutputStream, buffer: ByteArray, count: Int, part: File) {
    try {
      output.write(buffer, 0, count)
    } catch (_: IOException) {
      throw StorageProblem("cannot write ${part.path}")
    }
  }

  /**
   * `readAvailable` reports EOF for a channel closed with an error; treat that as a network break.
   */
  private fun checkClosed(channel: ByteReadChannel) {
    if (channel.closedCause != null) throw NetworkProblem()
  }

  private fun promote(part: File, name: String): Boolean {
    try {
      Files.move(
        part.toPath(),
        File(temporaryDir, name).toPath(),
        StandardCopyOption.REPLACE_EXISTING,
      )
    } catch (_: IOException) {
      fail(SpeechModelFailure.Storage)
      return false
    }
    return true
  }

  private suspend fun installFiles() {
    mutableState.value = SpeechModelState.Installing
    try {
      beforeInstall()
      val target = installedDir
      if (target.exists() && !target.deleteRecursively()) {
        throw StorageProblem("cannot replace ${target.path}")
      }
      Files.move(temporaryDir.toPath(), target.toPath())
      mutableState.value =
        SpeechModelState.Ready(model.files.sumOf { File(target, it.name).length() })
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      temporaryDir.deleteRecursively()
      verifiedBytes = 0L
      fail(SpeechModelFailure.Storage)
    }
  }

  /** Hook for tests that fail during installation; must never leave the state in Installing. */
  protected open suspend fun beforeInstall() {
    currentCoroutineContext().ensureActive()
  }

  private fun isVerified(file: SpeechModelFile): Boolean {
    val target = File(temporaryDir, file.name)
    if (!target.isFile || target.length() != file.bytes) return false
    return sha256(target)?.equals(file.sha256, ignoreCase = true) == true
  }

  private fun verifiedFromDisk(): Long = model.files.filter { isVerified(it) }.sumOf { it.bytes }

  private fun sha256(file: File): String? =
    try {
      val digest = MessageDigest.getInstance("SHA-256")
      FileInputStream(file).use { stream -> hashStream(stream, digest) }
      digest.digest().toHex()
    } catch (_: IOException) {
      null
    }

  private fun fail(reason: SpeechModelFailure) {
    if (reason == SpeechModelFailure.Storage) {
      // A full disk leaves up to a whole model in the temporary directory; free it at once.
      temporaryDir.deleteRecursively()
      verifiedBytes = 0L
    }
    mutableState.value = SpeechModelState.Failed(reason, remainingBytes())
  }

  /**
   * Refuses to start (or to fetch the next file) when the filesystem cannot hold the remaining
   * bytes plus the install margin. Nothing has been written for this file yet, so resumable `.part`
   * files stay on disk and a retry continues instead of starting over.
   */
  private fun hasRoomForRemaining(): Boolean {
    val remaining = remainingBytes()
    val needed = remaining + INSTALL_MARGIN_BYTES
    val usable = freeSpace.usableBytes(temporaryDir)
    if (usable >= needed) return true
    mutableState.value =
      SpeechModelState.Failed(SpeechModelFailure.Storage, remaining, needed - usable)
    return false
  }

  /**
   * Bytes still to fetch: verified files and the resumable `.part` files both count once, so the
   * figure matches what the next [download] really requests.
   */
  private fun remainingBytes(): Long =
    (model.totalBytes - verifiedBytes - partBytes()).coerceAtLeast(0L)

  private fun partBytes(): Long =
    model.files.sumOf { file ->
      val part = File(temporaryDir, "${file.name}.part")
      val size = if (part.isFile) part.length() else 0L
      if (size < file.bytes) size else 0L
    }

  override suspend fun delete() {
    mutex.withLock {
      withContext(io) {
        installedDir.deleteRecursively()
        temporaryDir.deleteRecursively()
      }
      verifiedBytes = 0L
      mutableState.value = SpeechModelState.NotInstalled(model.totalBytes)
    }
  }
}

/** Publishes progress after every 256 KiB and at the end of a file; never decreases. */
private class ProgressReporter(
  private val completedBytes: Long,
  initialBytes: Long,
  private val publish: (Long) -> Unit,
) {
  var bytes: Long = initialBytes
    private set

  private var checkpoint = initialBytes
  private var published = completedBytes + initialBytes

  init {
    publish(published)
  }

  /**
   * A 200 answer to a Range request restarts the file, but the displayed progress must not drop.
   */
  fun restart() {
    bytes = 0L
    checkpoint = 0L
  }

  fun add(count: Int) {
    bytes += count
    if (bytes - checkpoint >= PROGRESS_STEP_BYTES) {
      checkpoint = bytes
      publishIfHigher(completedBytes + bytes)
    }
  }

  fun finish() = publishIfHigher(completedBytes + bytes)

  private fun publishIfHigher(value: Long) {
    if (value > published) {
      published = value
      publish(value)
    }
  }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and BYTE_MASK) }
