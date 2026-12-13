package app.daze.night.desktop

import app.daze.night.playback.smart.AutomixModelCatalog
import app.daze.night.playback.smart.AutomixModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Downloads one model from the shared Android catalog without putting it in the installer. */
internal class DesktopAutomixModelStore(
    private val model: AutomixModelSpec,
    private val directory: Path,
    private val releaseBaseUrl: String = AutomixModelCatalog.RELEASE_BASE_URL,
    private val client: OkHttpClient = downloadClient(),
) {
    sealed interface State {
        data object Missing : State
        data class Downloading(val fraction: Float) : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val target = directory.resolve(model.fileName)
    private val partial = directory.resolve("${model.fileName}.part")
    private val _state = MutableStateFlow(if (isVerifiedFile(target)) State.Ready else State.Missing)
    val state: StateFlow<State> = _state.asStateFlow()

    private var downloadJob: Job? = null
    @Volatile private var failedAtMs = 0L

    @Volatile private var activeCall: Call? = null

    fun path(): String {
        if (isVerifiedFile(target)) {
            _state.value = State.Ready
            return target.toAbsolutePath().toString()
        }
        if (_state.value == State.Ready) _state.value = State.Missing
        request(force = false)
        throw FileNotFoundException("${model.fileName} has not been downloaded and verified")
    }

    /** Automatic requests observe a short cooldown after failure; the button bypasses it. */
    fun request() = request(force = false)

    fun download() = request(force = true)

    private fun request(force: Boolean) {
        synchronized(lock) {
            if (_state.value == State.Ready || downloadJob?.isActive == true) return
            if (!force && failedAtMs != 0L && System.currentTimeMillis() - failedAtMs < RETRY_AFTER_MS) return
            _state.value = State.Downloading(0f)
            downloadJob = scope.launch { fetch() }
        }
    }

    fun cancelDownload() {
        val job = synchronized(lock) { downloadJob }
        job?.cancel()
        activeCall?.cancel()
    }

    /** Leaves both the verified file and any interrupted part alone while a request is active. */
    fun delete(): Boolean {
        synchronized(lock) {
            if (downloadJob?.isActive == true) return false
            return try {
                Files.deleteIfExists(target)
                Files.deleteIfExists(partial)
                failedAtMs = 0L
                _state.value = State.Missing
                true
            } catch (failure: IOException) {
                _state.value = State.Failed("Could not remove the model: ${failure.message.orEmpty()}")
                false
            }
        }
    }

    fun close() {
        cancelDownload()
        scope.cancel()
    }

    private suspend fun fetch() {
        try {
            Files.createDirectories(directory)
            val request = Request.Builder()
                .url(releaseBaseUrl + model.fileName)
                .build()
            val call = client.newCall(request)
            activeCall = call
            currentCoroutineContext().ensureActive()
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${model.fileName}")
                val body = response.body
                val digest = MessageDigest.getInstance("SHA-256")
                var read = 0L
                body.byteStream().use { input ->
                    Files.newOutputStream(partial).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            read += count
                            if (read > model.bytes) throw IOException("${model.fileName} is larger than expected")
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            _state.value = State.Downloading((read.toFloat() / model.bytes).coerceIn(0f, 1f))
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                val hash = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
                if (read != model.bytes || hash != model.sha256) {
                    throw IOException("${model.fileName} failed size or SHA-256 verification")
                }
            }
            currentCoroutineContext().ensureActive()
            try {
                Files.move(partial, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING)
            }
            failedAtMs = 0L
            _state.value = State.Ready
        } catch (cancelled: CancellationException) {
            Files.deleteIfExists(partial)
            _state.value = State.Missing
            throw cancelled
        } catch (failure: Exception) {
            Files.deleteIfExists(partial)
            if (currentCoroutineContext().isActive) {
                failedAtMs = System.currentTimeMillis()
                _state.value = State.Failed(failure.message?.take(180).orEmpty().ifBlank { "Download failed" })
            } else {
                _state.value = State.Missing
            }
        } finally {
            activeCall = null
        }
    }

    private fun isVerifiedFile(file: Path): Boolean {
        if (!Files.isRegularFile(file) || runCatching { Files.size(file) }.getOrNull() != model.bytes) return false
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) } == model.sha256
        }.getOrDefault(false)
    }

    private companion object {
        const val RETRY_AFTER_MS = 2 * 60_000L

        fun downloadClient() = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.MINUTES)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}

/** The single Beat This! model the Desktop analyzer actually runs. */
internal object DesktopAutomixModels {
    val modelBytes: Long = AutomixModelCatalog.BEAT.bytes

    private val store by lazy {
        DesktopAutomixModelStore(
            model = AutomixModelCatalog.BEAT,
            directory = DesktopAnalysisRuntime.analysisHome().toPath().resolve("models"),
        )
    }

    val state: StateFlow<DesktopAutomixModelStore.State> get() = store.state

    fun path(asset: String): String {
        require(asset == AutomixModelCatalog.BEAT.fileName) { "Desktop does not use the $asset model" }
        return store.path()
    }

    fun request() = store.request()

    fun download() = store.download()

    fun cancelDownload() = store.cancelDownload()

    fun delete(): Boolean = store.delete()
}
