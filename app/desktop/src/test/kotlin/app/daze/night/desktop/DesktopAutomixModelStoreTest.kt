package app.daze.night.desktop

import app.daze.night.playback.smart.AutomixModelSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class DesktopAutomixModelStoreTest {

    @Test
    fun verifiedDownloadIsInstalledAtomicallyAndCanBeDeleted() = runBlocking {
        val bytes = "verified tiny model".toByteArray()
        val model = spec(bytes)
        val server = serve(bytes)
        val directory = Files.createTempDirectory("daze-automix-model-")
        val store = store(model, directory, server)
        try {
            store.download()
            assertIs<DesktopAutomixModelStore.State.Ready>(awaitTerminal(store))
            assertContentEquals(bytes, Files.readAllBytes(directory.resolve(model.fileName)))
            assertFalse(Files.exists(directory.resolve("${model.fileName}.part")))
            assertTrue(Files.exists(store.path().let { java.nio.file.Path.of(it) }))

            assertTrue(store.delete())
            assertIs<DesktopAutomixModelStore.State.Missing>(store.state.value)
            assertFalse(Files.exists(directory.resolve(model.fileName)))
        } finally {
            store.close()
            server.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun sizeOrHashMismatchNeverLeavesAnInstalledModel() = runBlocking {
        val bytes = "corrupt tiny model".toByteArray()
        val model = spec(bytes, sha256 = "0".repeat(64))
        val server = serve(bytes)
        val directory = Files.createTempDirectory("daze-automix-invalid-")
        val store = store(model, directory, server)
        try {
            store.download()
            val state = awaitTerminal(store)
            assertIs<DesktopAutomixModelStore.State.Failed>(state)
            assertFalse(Files.exists(directory.resolve(model.fileName)))
            assertFalse(Files.exists(directory.resolve("${model.fileName}.part")))
        } finally {
            store.close()
            server.close()
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun cancelStopsTheRequestAndRemovesItsPartialFile() = runBlocking {
        val bytes = ByteArray(4 * 1024 * 1024) { (it % 251).toByte() }
        val model = spec(bytes)
        val server = serve(bytes, chunkDelayMs = 2)
        val directory = Files.createTempDirectory("daze-automix-cancel-")
        val store = store(model, directory, server)
        try {
            store.download()
            withTimeout(5_000) {
                store.state.first { it is DesktopAutomixModelStore.State.Downloading && it.fraction > 0f }
            }
            store.cancelDownload()
            withTimeout(5_000) {
                store.state.first { it is DesktopAutomixModelStore.State.Missing }
            }
            assertFalse(Files.exists(directory.resolve(model.fileName)))
            assertFalse(Files.exists(directory.resolve("${model.fileName}.part")))
        } finally {
            store.close()
            server.close()
            directory.toFile().deleteRecursively()
        }
    }

    private suspend fun awaitTerminal(store: DesktopAutomixModelStore) = withTimeout(5_000) {
        store.state.first {
            it is DesktopAutomixModelStore.State.Ready || it is DesktopAutomixModelStore.State.Failed
        }
    }

    private fun spec(bytes: ByteArray, sha256: String = bytes.sha256()) = AutomixModelSpec(
        fileName = "test_model.onnx",
        bytes = bytes.size.toLong(),
        sha256 = sha256,
    )

    private fun store(model: AutomixModelSpec, directory: java.nio.file.Path, server: ServerSocket) =
        DesktopAutomixModelStore(
            model = model,
            directory = directory,
            releaseBaseUrl = "http://127.0.0.1:${server.localPort}/model_",
            client = OkHttpClient(),
        )

    private fun serve(bytes: ByteArray, chunkDelayMs: Long = 0): ServerSocket {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        thread(name = "test-model-server", isDaemon = true) {
            try {
                server.accept().use { socket ->
                    readRequestHeaders(socket)
                    val output = BufferedOutputStream(socket.getOutputStream())
                    output.write(
                        ("HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/octet-stream\r\n" +
                            "Content-Length: ${bytes.size}\r\n" +
                            "Connection: close\r\n\r\n").toByteArray(),
                    )
                    output.flush()
                    var at = 0
                    while (at < bytes.size) {
                        val count = minOf(16 * 1024, bytes.size - at)
                        output.write(bytes, at, count)
                        output.flush()
                        at += count
                        if (chunkDelayMs > 0) Thread.sleep(chunkDelayMs)
                    }
                }
            } catch (_: SocketException) {
                // Cancellation intentionally closes the request socket.
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } finally {
                runCatching { server.close() }
            }
        }
        return server
    }

    private fun readRequestHeaders(socket: java.net.Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        var suffix = ""
        while (true) {
            val next = input.read()
            if (next < 0) return
            suffix = (suffix + next.toChar()).takeLast(4)
            if (suffix == "\r\n\r\n") return
        }
    }

    private fun ByteArray.sha256(): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(this)
        return hash.joinToString("") { "%02x".format(it) }
    }
}
