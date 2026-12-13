package app.daze.night.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import app.daze.night.data.YtMusicRepository
import app.daze.night.data.canvas.CanvasArtwork
import app.daze.night.data.canvas.CanvasSource
import app.daze.night.data.innertube.InnerTubeXResolver
import app.daze.night.data.model.Song
import app.daze.night.ui.player.CanvasContentMode
import app.daze.night.ui.player.CanvasVideoSpec
import app.daze.night.ui.player.MusicVideoQualityUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.LinkedHashSet

/** A track explicitly switched to its video stays video even with music-only preference enabled. */
internal object DesktopMusicVideoSelection {
    private val persistence by lazy { DesktopPersistence() }
    private val keptVideoIds = LinkedHashSet(
        persistence.string(KEY, "").split(',').filter(String::isNotBlank).takeLast(MAX_REMEMBERED),
    )

    @Synchronized
    fun prefersVideo(videoId: String): Boolean = videoId in keptVideoIds

    @Synchronized
    fun keepVideo(videoId: String) = update(videoId, keep = true)

    @Synchronized
    fun useAudio(videoId: String) = update(videoId, keep = false)

    private fun update(videoId: String, keep: Boolean) {
        if (keep) {
            keptVideoIds.remove(videoId)
            keptVideoIds.add(videoId)
        } else {
            keptVideoIds.remove(videoId)
        }
        while (keptVideoIds.size > MAX_REMEMBERED) keptVideoIds.remove(keptVideoIds.first())
        persistence.saveString(KEY, keptVideoIds.joinToString(","))
    }

    private const val KEY = "explicit_music_video_ids"
    private const val MAX_REMEMBERED = 128
}

/** Last-resort animated artwork: a verified YouTube music-video counterpart, never its thumbnail. */
internal object DesktopYouTubeCanvasFallback {

    private data class Entry(val savedAt: Long, val artwork: CanvasArtwork?)

    private val cache = LinkedHashMap<String, Entry>(32, 0.75f, true)
    private val lock = Mutex()

    fun cached(song: Song): CanvasArtwork? = synchronized(cache) {
        cache[song.videoId]?.takeIf { !it.expired() }?.artwork
    }

    suspend fun lookup(song: Song): CanvasArtwork? = lock.withLock {
        if (song.videoId.isBlank() || song.isVideo || song.localUri != null || song.localPath != null) return@withLock null
        synchronized(cache) {
            cache[song.videoId]?.takeIf { !it.expired() }?.let { return@withLock it.artwork }
        }

        val found = withContext(Dispatchers.IO) {
            val video = runCatching { YtMusicRepository.resolveVideo(song) }.getOrNull()
                ?.takeIf { it.isVideo && it.videoId != song.videoId }
                ?: return@withContext null
            val stream = runCatching { InnerTubeXResolver.extractVideo(video.videoId, VIDEO_MAX_HEIGHT) }
                .getOrNull()
                ?.takeIf { it.url.isNotBlank() && it.aspect >= MIN_VIDEO_ASPECT }
                ?: return@withContext null
            CanvasArtwork(
                url = stream.url,
                title = song.title,
                artist = song.artist,
                album = song.albumName,
                source = CanvasSource.OTHER,
                streamHeaders = stream.headers,
                isDirectVideoStream = true,
            )
        }
        synchronized(cache) {
            cache[song.videoId] = Entry(System.currentTimeMillis(), found)
            while (cache.size > MAX_ENTRIES) cache.remove(cache.keys.first())
        }
        found
    }

    private fun Entry.expired(): Boolean =
        System.currentTimeMillis() - savedAt > if (artwork == null) MISS_TTL_MS else STREAM_TTL_MS

    private const val VIDEO_MAX_HEIGHT = 720
    private const val MIN_VIDEO_ASPECT = 0.9f
    private const val MAX_ENTRIES = 64
    private const val MISS_TTL_MS = 5 * 60 * 1_000L
    private const val STREAM_TTL_MS = 25 * 60 * 1_000L
}

/** The muted FFmpeg surface used for a switched-to music video in the shared player. */
internal object DesktopMusicVideo {

    private val _aspect = MutableStateFlow(16f / 9f)
    val aspect = _aspect.asStateFlow()

    private val _quality = MutableStateFlow(MusicVideoQualityUi())
    val quality = _quality.asStateFlow()

    fun setQuality(height: Int?) {
        _quality.value = _quality.value.copy(held = height, activeHeight = null)
    }

    @Composable
    fun Surface(videoId: String, fit: Boolean, onRenderedChanged: (Boolean) -> Unit, modifier: Modifier) {
        val playback by DesktopPlayerHost.playbackState.collectAsState()
        val selectedQuality by quality.collectAsState()
        var canvas by remember(videoId, selectedQuality.held) { mutableStateOf<CanvasArtwork?>(null) }

        LaunchedEffect(videoId, selectedQuality.held) {
            canvas = withContext(Dispatchers.IO) {
                runCatching {
                    InnerTubeXResolver.extractVideo(videoId, selectedQuality.held ?: VIDEO_MAX_HEIGHT)
                }.getOrNull()
            }?.takeIf { it.url.isNotBlank() }?.let { stream ->
                _quality.value = _quality.value.copy(heights = stream.heights, activeHeight = stream.height)
                CanvasArtwork(
                    url = stream.url,
                    source = CanvasSource.OTHER,
                    streamHeaders = stream.headers,
                    isDirectVideoStream = true,
                )
            }
        }

        val current = canvas ?: run {
            LaunchedEffect(videoId, onRenderedChanged) { onRenderedChanged(false) }
            return
        }
        DesktopCanvasVideo(
            spec = CanvasVideoSpec(
                canvas = current,
                isPlaying = playback.isPlaying,
                contentMode = if (fit) CanvasContentMode.FIT_PORTRAIT else CanvasContentMode.CROP,
                alignPortraitTop = false,
                onAspectRatioChanged = { _aspect.value = it },
                portraitRevealBounds = IntSize.Zero,
                presentationAlpha = { 1f },
                onRenderedChanged = onRenderedChanged,
                onFrameCaptured = {},
                refreshFrameEveryMs = null,
                frameCapturePx = 0,
                onCoverChanged = {},
                bottomFade = 0f,
                bottomFadeEndPx = null,
                pausedForTransition = playback.awaitingAudio,
                resumeDelayMs = 0L,
                startPositionMs = playback.positionMs,
                revealInstantly = true,
                captureStill = false,
                onStillCaptured = { _, _ -> },
                onResumed = {},
            ),
            modifier = modifier,
        )
    }

    private const val VIDEO_MAX_HEIGHT = 720
}
