package app.daze.night.desktop

import app.daze.night.data.innertube.Innertube
import app.daze.night.data.lyrics.LyricsRepository
import app.daze.night.data.lyrics.LyricsSource
import app.daze.night.data.model.Song
import app.daze.night.data.model.durationMillis
import app.daze.night.ui.replay.year.BestPart
import app.daze.night.ui.replay.year.BestPartStart
import app.daze.night.ui.replay.year.Heatmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/** Desktop counterpart of the phone's heatmap and synced-lyrics lookup. */
internal object DesktopBestParts {
    private val starts = ConcurrentHashMap<String, BestPartStart>()
    private val heats = ConcurrentHashMap<String, Heatmap?>()

    suspend fun startFor(song: Song): BestPartStart {
        starts[song.videoId]?.let { return it }
        val duration = song.durationText.durationMillis()
        val heat = heats[song.videoId] ?: heatmap(song)?.also { heats[song.videoId] = it }
        val lines = if (DesktopPlayerSettings.syncedLyrics.value && duration > 0) {
            withTimeoutOrNull(LYRICS_TIMEOUT_MS) {
                try {
                    LyricsRepository.lyrics(
                        videoId = song.videoId,
                        title = song.title,
                        artist = song.artist,
                        durationMs = duration,
                        album = song.albumName,
                        sources = LyricsSource.offered.toSet(),
                        order = LyricsSource.offered,
                    )?.lines?.takeIf { found -> found.any { !it.isGap && it.timeMs >= 0 } }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    DesktopTrackLog.log("best part: lyrics lookup failed: ${failure.message}")
                    null
                }
            }.orEmpty()
        } else emptyList()
        val answer = BestPart.pick(heat, lines, duration)
        if (answer.source != BestPartStart.Source.FALLBACK) starts[song.videoId] = answer
        return answer
    }

    private suspend fun heatmap(song: Song): Heatmap? {
        if (song.localUri != null || !YOUTUBE_ID.matches(song.videoId)) return null
        return withTimeoutOrNull(HEATMAP_TIMEOUT_MS) {
            try {
                BestPart.parseHeatmap(Innertube.webNext(song.videoId))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                DesktopTrackLog.log("best part: no heatmap for ${song.videoId}: ${failure.message}")
                null
            }
        }
    }

    private const val HEATMAP_TIMEOUT_MS = 8_000L
    private const val LYRICS_TIMEOUT_MS = 6_000L
    private val YOUTUBE_ID = Regex("[A-Za-z0-9_-]{11}")
}
