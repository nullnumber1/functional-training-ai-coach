package com.nullnumber1.aifit.core.speech

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.InternalAPI
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

private const val BASE_URL = "https://model.example/files/"
private const val INSTALL_MARGIN = 50L * 1024 * 1024

@OptIn(ExperimentalCoroutinesApi::class, InternalAPI::class)
class DownloadingSpeechModelManagerTest {
  private lateinit var scheduler: TestCoroutineScheduler
  private lateinit var filesDir: File

  @BeforeTest
  fun setUp() {
    scheduler = TestCoroutineScheduler()
    filesDir = Files.createTempDirectory("speech-files").toFile()
  }

  @AfterTest
  fun tearDown() {
    filesDir.deleteRecursively()
  }

  @Test
  fun `installed model is ready on creation and downloads nothing`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to "abc".toByteArray(), "b.txt" to "de".toByteArray())
      val dir = installed(f)
      assertTrue(dir.mkdirs())
      f.contents.forEach { (name, bytes) -> File(dir, name).writeBytes(bytes) }
      val engine = MockEngine { respond("unused", HttpStatusCode.OK) }
      val manager = manager(f, engine)

      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
      manager.download()

      assertEquals(0, engine.requestHistory.size)
    }

  @Test
  fun `files are fetched in order and installed without leftovers`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(4096), "b.txt" to "hello".toByteArray())
      val engine = fileEngine(f)
      val manager = manager(f, engine)
      val states = mutableListOf<SpeechModelState>()
      val collector = collect(manager, states)

      manager.download()
      collector.cancel()

      assertEquals(
        f.names.map { BASE_URL + it },
        engine.requestHistory.map { it.url.toString() },
      )
      val progress = states.filterIsInstance<SpeechModelState.Downloading>()
      assertTrue(progress.isNotEmpty())
      progress.zipWithNext().forEach { (a, b) ->
        assertTrue(b.downloadedBytes >= a.downloadedBytes, "$a -> $b")
      }
      assertEquals(f.model.totalBytes, progress.last().downloadedBytes)
      assertTrue(progress.all { it.totalBytes == f.model.totalBytes })
      assertEquals(SpeechModelState.Installing, states[states.size - 2])
      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
      f.contents.forEach { (name, bytes) ->
        assertContentEquals(bytes, File(installed(f), name).readBytes())
      }
      assertFalse(temporaryDir(f).exists())
      manager.download()
      assertEquals(2, engine.requestHistory.size)
    }

  @Test
  fun `progress is throttled to 256 KiB and ends at the exact total`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(600 * 1024))
      val manager = manager(f, fileEngine(f))
      val states = mutableListOf<SpeechModelState>()
      val collector = collect(manager, states)

      manager.download()
      collector.cancel()

      val progress = states.filterIsInstance<SpeechModelState.Downloading>()
      assertTrue(progress.size in 2..4, progress.toString())
      assertEquals(0L, progress.first().downloadedBytes)
      assertEquals(f.model.totalBytes, progress.last().downloadedBytes)
      progress.zipWithNext().forEach { (a, b) ->
        assertTrue(
          b.downloadedBytes - a.downloadedBytes >= 256 * 1024 ||
            b.downloadedBytes == f.model.totalBytes,
        )
      }
    }

  @Test
  fun `partial network failure resumes with Range and keeps verified files`() =
    runTest(dispatcher()) {
      val f =
        fixture(
          "a.bin" to ByteArray(4096) { (it * 7 + 3).toByte() },
          "b.txt" to ByteArray(600 * 1024) { (it * 31 + 11).toByte() },
        )
      val body = ByteChannel(autoFlush = true)
      body.writeBuffer.write(f.contents.getValue("b.txt").copyOfRange(0, 300 * 1024))
      body.flushWriteBuffer()
      val broken = MockEngine { request ->
        if (request.url.toString().endsWith("b.txt")) {
          respond(body, HttpStatusCode.OK)
        } else {
          respond(f.contents.getValue("a.bin"), HttpStatusCode.OK)
        }
      }
      val first = manager(f, broken)
      val firstStates = mutableListOf<SpeechModelState>()
      val firstCollector = collect(first, firstStates)
      // Once part of the second file is written, the connection breaks with an IOException.
      val watcher =
        CoroutineScope(UnconfinedTestDispatcher(scheduler)).launch {
          first.state.collect { state ->
            if (
              state is SpeechModelState.Downloading && state.downloadedBytes >= 4096 + 256 * 1024
            ) {
              body.cancel(IOException("connection cut"))
            }
          }
        }

      first.download()
      watcher.cancel()
      firstCollector.cancel()

      // The verified first file and the saved part of the second one both count as fetched.
      val left = f.model.totalBytes - 4096 - part(f, "b.txt").length()
      assertEquals(SpeechModelState.Failed(SpeechModelFailure.Network, left), first.state.value)
      assertTrue(
        firstStates.all {
          it !is SpeechModelState.Downloading || it.downloadedBytes <= f.model.totalBytes
        },
      )
      assertTrue(staged(f, "a.bin").isFile)
      val saved = part(f, "b.txt").length()
      assertTrue(saved in 1 until f.model.totalBytes)
      assertFalse(installed(f).exists())

      val resumed = partialEngine(f, "b.txt", saved.toInt())
      val secondStates = mutableListOf<SpeechModelState>()
      val second = manager(f, resumed)
      assertEquals(SpeechModelState.NotInstalled(left), second.state.value)
      val secondCollector = collect(second, secondStates)
      second.download()
      secondCollector.cancel()

      assertEquals(listOf(BASE_URL + "b.txt"), resumed.requestHistory.map { it.url.toString() })
      assertEquals("bytes=$saved-", resumed.requestHistory.single().headers[HttpHeaders.Range])
      f.contents.forEach { (name, bytes) ->
        assertContentEquals(bytes, File(installed(f), name).readBytes())
      }
      assertEquals(SpeechModelState.Ready(f.model.totalBytes), second.state.value)
      assertMonotonic(secondStates, f.model.totalBytes)
    }

  @Test
  fun `server ignoring Range rewrites the part from scratch`() =
    runTest(dispatcher()) {
      val f =
        fixture(
          "a.bin" to ByteArray(32) { (it + 1).toByte() },
          "b.txt" to ByteArray(4096) { (it * 13 + 5).toByte() },
        )
      assertTrue(temporaryDir(f).mkdirs())
      part(f, "b.txt").writeBytes(f.contents.getValue("b.txt").copyOfRange(0, 1000))
      val engine = MockEngine { request ->
        val name = request.url.toString().removePrefix(BASE_URL)
        if (name == "b.txt") assertEquals("bytes=1000-", request.headers[HttpHeaders.Range])
        respond(f.contents.getValue(name), HttpStatusCode.OK)
      }
      val manager = manager(f, engine)
      val states = mutableListOf<SpeechModelState>()
      val collector = collect(manager, states)

      manager.download()
      collector.cancel()

      assertContentEquals(f.contents.getValue("b.txt"), File(installed(f), "b.txt").readBytes())
      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
      assertMonotonic(states, f.model.totalBytes)
    }

  @Test
  fun `already verified files are counted once and the remainder is correct`() =
    runTest(dispatcher()) {
      val f =
        fixture(
          "a.bin" to ByteArray(4096) { (it * 3 + 1).toByte() },
          "b.bin" to ByteArray(4096) { (it * 5 + 2).toByte() },
          "c.bin" to ByteArray(4096) { (it * 7 + 3).toByte() },
        )
      val first =
        manager(
          f,
          MockEngine { request ->
            val name = request.url.toString().removePrefix(BASE_URL)
            if (name == "c.bin") throw IOException("offline")
            respond(f.contents.getValue(name), HttpStatusCode.OK)
          },
        )
      first.download()

      val requested = mutableListOf<String>()
      val second =
        manager(
          f,
          MockEngine { request ->
            val name = request.url.toString().removePrefix(BASE_URL)
            requested += name
            throw IOException("still offline")
          },
        )
      val states = mutableListOf<SpeechModelState>()
      val collector = collect(second, states)
      second.download()
      collector.cancel()

      assertEquals(listOf("c.bin"), requested)
      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Network, 4096),
        second.state.value,
      )
      assertMonotonic(states, f.model.totalBytes)
    }

  @Test
  fun `checksum mismatch deletes only the bad part and keeps verified files`() =
    runTest(dispatcher()) {
      val bad = "wrong".toByteArray().sha256()
      val model =
        SpeechModel(
          id = "test-model",
          baseUrl = BASE_URL,
          files =
            listOf(
              SpeechModelFile("a.bin", 4096, ByteArray(4096) { it.toByte() }.sha256()),
              SpeechModelFile("b.txt", 4096, bad),
            ),
        )
      val f =
        Fixture(
          model,
          mapOf("a.bin" to ByteArray(4096) { it.toByte() }, "b.txt" to ByteArray(4096)),
        )
      val manager = manager(f, fileEngine(f))

      manager.download()

      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Checksum, 4096),
        manager.state.value,
      )
      assertFalse(part(f, "b.txt").exists())
      assertTrue(staged(f, "a.bin").isFile)
      assertFalse(installed(f).exists())
    }

  @Test
  fun `cancellation keeps artifacts and the next download resumes`() =
    runTest(dispatcher()) {
      val f =
        fixture(
          "a.bin" to ByteArray(4096) { (it * 7 + 3).toByte() },
          "b.bin" to ByteArray(600 * 1024) { (it * 31 + 11).toByte() },
        )
      val suspended = ByteChannel(autoFlush = true)
      suspended.writeBuffer.write(f.contents.getValue("b.bin").copyOfRange(0, 300 * 1024))
      suspended.flushWriteBuffer()
      val engine = MockEngine { request ->
        if (request.url.toString().endsWith("b.bin")) {
          respond(suspended, HttpStatusCode.OK)
        } else {
          respond(f.contents.getValue("a.bin"), HttpStatusCode.OK)
        }
      }
      val manager = manager(f, engine)
      var download: Job? = null
      val watcher =
        launch(UnconfinedTestDispatcher(scheduler)) {
          manager.state.collect { state ->
            if (
              state is SpeechModelState.Downloading && state.downloadedBytes > 4096 + 200 * 1024
            ) {
              download?.cancel()
            }
          }
        }
      var thrown: CancellationException? = null
      download =
        launch(dispatcher()) {
          try {
            manager.download()
          } catch (cancelled: CancellationException) {
            thrown = cancelled
          }
        }
      download.join()
      watcher.cancel()

      assertTrue(thrown != null)
      val kept = part(f, "b.bin").length()
      assertTrue(kept > 0L)
      assertEquals(
        SpeechModelState.NotInstalled(f.model.totalBytes - 4096 - kept),
        manager.state.value,
      )
      assertTrue(staged(f, "a.bin").isFile)
      assertFalse(installed(f).exists())

      val resumed = partialEngine(f, "b.bin", part(f, "b.bin").length().toInt())
      manager(f, resumed).download()

      f.contents.forEach { (name, bytes) ->
        assertContentEquals(bytes, File(installed(f), name).readBytes())
      }
    }

  @Test
  fun `http error is a network failure`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(16))
      val manager = manager(f, MockEngine { respond("busy", HttpStatusCode.ServiceUnavailable) })

      manager.download()

      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Network, f.model.totalBytes),
        manager.state.value,
      )
      assertFalse(part(f, "a.bin").exists())
      assertFalse(installed(f).exists())
    }

  @Test
  fun `no free space before the start fails with the bytes to free and makes no request`() =
    runTest(dispatcher()) {
      val f =
        fixture("a.bin" to ByteArray(4096), "b.bin" to ByteArray(4096), "c.bin" to ByteArray(16))
      assertTrue(temporaryDir(f).mkdirs())
      val kept = part(f, "a.bin")
      kept.writeBytes(f.contents.getValue("a.bin").copyOfRange(0, 1000))
      val usable = 2048L
      val engine = fileEngine(f)
      val space = FakeFreeSpace(mutableListOf(usable))
      val manager = manager(f, engine, space)

      manager.download()

      val left = f.model.totalBytes - 1000L
      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Storage, left, left + INSTALL_MARGIN - usable),
        manager.state.value,
      )
      assertEquals(listOf(temporaryDir(f)), space.queried)
      assertEquals(0, engine.requestHistory.size)
      assertTrue(kept.isFile)
      assertEquals(1000L, kept.length())
    }

  @Test
  fun `space runs out after the first file keeps it verified and skips the second`() =
    runTest(dispatcher()) {
      val secondBytes = 600 * 1024
      val f = fixture("a.bin" to ByteArray(4096), "b.bin" to ByteArray(secondBytes))
      val engine = fileEngine(f)
      // The start and the first-file check both cover the whole model; the second sees only b.bin.
      val fitsWholeModel = f.model.totalBytes + INSTALL_MARGIN
      val tooSmall = 1024L
      val manager =
        manager(
          f,
          engine,
          FakeFreeSpace(mutableListOf(fitsWholeModel, fitsWholeModel, tooSmall)),
        )

      manager.download()

      assertEquals(
        SpeechModelState.Failed(
          SpeechModelFailure.Storage,
          secondBytes.toLong(),
          secondBytes.toLong() + INSTALL_MARGIN - tooSmall,
        ),
        manager.state.value,
      )
      assertEquals(listOf(BASE_URL + "a.bin"), engine.requestHistory.map { it.url.toString() })
      assertTrue(staged(f, "a.bin").isFile)
      assertFalse(part(f, "b.bin").exists())
      assertFalse(installed(f).exists())
    }

  @Test
  fun `enough space keeps the unchanged download and install behaviour`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(4096), "b.bin" to ByteArray(4096))
      val engine = fileEngine(f)
      val manager = manager(f, engine, FakeFreeSpace(mutableListOf()))

      manager.download()

      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
      assertEquals(f.names.map { BASE_URL + it }, engine.requestHistory.map { it.url.toString() })
      assertFalse(temporaryDir(f).exists())
    }

  @Test
  fun `storage failure removes the temporary directory`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(4096))
      assertTrue(temporaryDir(f).mkdirs())
      // A directory at the part path makes opening the output stream fail with a storage error.
      assertTrue(part(f, "a.bin").mkdirs())
      val manager = manager(f, fileEngine(f))

      manager.download()

      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Storage, f.model.totalBytes),
        manager.state.value,
      )
      assertFalse(temporaryDir(f).exists())
    }

  @Test
  fun `unexpected install error is a storage failure and a retry recovers`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(16))
      var attempts = 0
      val manager =
        FailingInstallManager(
          f.model,
          filesDir,
          HttpClient(fileEngine(f)),
          dispatcher(),
          FakeFreeSpace(mutableListOf()),
        ) {
          if (attempts++ == 0) throw IllegalStateException("broken installation")
        }

      manager.download()

      assertEquals(
        SpeechModelState.Failed(SpeechModelFailure.Storage, f.model.totalBytes),
        manager.state.value,
      )
      assertFalse(temporaryDir(f).exists())
      assertFalse(installed(f).exists())

      manager.download()

      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
    }

  @Test
  fun `cancellation while installing never stays Installing`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(16))
      val manager = manager(f, fileEngine(f))
      var download: Job? = null
      val watcher =
        launch(UnconfinedTestDispatcher(scheduler)) {
          manager.state.collect { state ->
            if (state is SpeechModelState.Installing) download?.cancel()
          }
        }
      var thrown: CancellationException? = null
      download =
        launch(dispatcher()) {
          try {
            manager.download()
          } catch (cancelled: CancellationException) {
            thrown = cancelled
          }
        }
      download.join()
      watcher.cancel()

      assertTrue(thrown != null)
      assertEquals(SpeechModelState.NotInstalled(0L), manager.state.value)
      assertFalse(installed(f).exists())
    }

  @Test
  fun `delete removes the installed model and partial artifacts`() =
    runTest(dispatcher()) {
      val f = fixture("a.bin" to ByteArray(16))
      val manager = manager(f, fileEngine(f))
      manager.download()
      assertTrue(temporaryDir(f).mkdirs())
      val stray = part(f, "a.bin")
      stray.writeBytes("partial".toByteArray())

      manager.delete()

      assertEquals(SpeechModelState.NotInstalled(f.model.totalBytes), manager.state.value)
      assertFalse(installed(f).exists())
      assertFalse(stray.exists())
      manager.download()
      assertEquals(SpeechModelState.Ready(f.model.totalBytes), manager.state.value)
    }

  @Test
  fun `GigaAmV4 lists the four release files in order and their total`() {
    val model = SpeechModel.GigaAmV4
    assertEquals("giga-am-v4-ru-en-punct", model.id)
    assertEquals(
      listOf("tokens.txt", "joiner.onnx", "decoder.onnx", "encoder.int8.onnx"),
      model.files.map { it.name },
    )
    assertEquals(247_400_177L, model.totalBytes)
    assertTrue(model.baseUrl.startsWith("https://github.com/"))
    assertTrue(model.baseUrl.endsWith("/giga-am-v4-ru-en-2026-11-28/"))
    assertTrue(model.files.all { it.bytes > 0L && it.sha256.length == 64 })
  }

  private class FailingInstallManager(
    model: SpeechModel,
    filesDir: File,
    client: HttpClient,
    io: CoroutineDispatcher,
    freeSpace: FreeSpace,
    private val failInstall: () -> Unit,
  ) : DownloadingSpeechModelManager(model, filesDir, client, io, freeSpace) {
    override suspend fun beforeInstall() {
      failInstall()
      super.beforeInstall()
    }
  }

  /**
   * Hands out the queued values, then unbounded space; records the directory it was asked about.
   */
  private class FakeFreeSpace(private val results: MutableList<Long>) : FreeSpace {
    val queried = mutableListOf<File>()

    override fun usableBytes(dir: File): Long {
      queried += dir
      return if (results.isEmpty()) Long.MAX_VALUE / 4 else results.removeAt(0)
    }
  }

  private fun assertMonotonic(states: List<SpeechModelState>, total: Long) {
    val progress = states.filterIsInstance<SpeechModelState.Downloading>()
    assertTrue(progress.isNotEmpty())
    assertTrue(progress.all { it.totalBytes == total })
    assertTrue(progress.all { it.downloadedBytes <= total }, progress.toString())
    progress.zipWithNext().forEach { (a, b) ->
      assertTrue(b.downloadedBytes >= a.downloadedBytes, "$a -> $b")
    }
    if (states.lastOrNull() is SpeechModelState.Ready) {
      assertEquals(total, progress.last().downloadedBytes)
    }
  }

  private fun dispatcher() = StandardTestDispatcher(scheduler)

  private fun manager(
    f: Fixture,
    engine: HttpClientEngine,
    freeSpace: FreeSpace = FakeFreeSpace(mutableListOf()),
  ) = DownloadingSpeechModelManager(f.model, filesDir, HttpClient(engine), dispatcher(), freeSpace)

  private fun fixture(vararg entries: Pair<String, ByteArray>): Fixture {
    val contents = entries.toMap()
    return Fixture(
      SpeechModel(
        id = "test-model",
        baseUrl = BASE_URL,
        files =
          contents.map { (name, bytes) ->
            SpeechModelFile(name, bytes.size.toLong(), bytes.sha256())
          },
      ),
      contents,
    )
  }

  private fun fileEngine(f: Fixture) = MockEngine { request ->
    respond(f.contents.getValue(request.url.toString().removePrefix(BASE_URL)), HttpStatusCode.OK)
  }

  /** Serves an already partially downloaded file with 206; earlier files must not be requested. */
  private fun partialEngine(f: Fixture, name: String, from: Int) = MockEngine { request ->
    assertEquals(name, request.url.toString().removePrefix(BASE_URL))
    assertEquals("bytes=$from-", request.headers[HttpHeaders.Range])
    val bytes = f.contents.getValue(name)
    respond(
      bytes.copyOfRange(from, bytes.size),
      HttpStatusCode.PartialContent,
      headersOf(HttpHeaders.ContentRange, "bytes $from-${bytes.size - 1}/${bytes.size}"),
    )
  }

  private fun collect(manager: SpeechModelManager, into: MutableList<SpeechModelState>): Job =
    CoroutineScope(UnconfinedTestDispatcher(scheduler)).launch {
      manager.state.collect { into.add(it) }
    }

  private fun installed(f: Fixture) = File(filesDir, "speech/${f.model.id}")

  private fun temporaryDir(f: Fixture) = File(filesDir, "speech/${f.model.id}.tmp")

  private fun staged(f: Fixture, name: String) = File(temporaryDir(f), name)

  private fun part(f: Fixture, name: String) = File(temporaryDir(f), "$name.part")

  private fun ByteArray.sha256(): String =
    MessageDigest.getInstance("SHA-256").digest(this).joinToString("") {
      "%02x".format(it.toInt() and 0xff)
    }

  private data class Fixture(val model: SpeechModel, val contents: Map<String, ByteArray>) {
    val names: List<String>
      get() = model.files.map { it.name }
  }
}
