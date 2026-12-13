package app.daze.night.desktop

import app.daze.night.data.canvas.CommunityCanvasIndex
import app.daze.night.data.canvas.normalizeForMatch
import kotlinx.coroutines.flow.MutableStateFlow

/** Daze's Community Canvas playback index; the upload Worker itself is not a playback endpoint. */
internal object DesktopCommunityCanvas {
    private const val TTL_MS = 30L * 60 * 1000
    private const val RETRY_MS = 2L * 60 * 1000

    val availability = MutableStateFlow("Not checked")

    @Volatile private var entries = emptyList<CommunityCanvasIndex.Item>()
    @Volatile private var successfulFetchAtMs = 0L
    @Volatile private var retryAfterMs = 0L
    @Volatile private var hasSuccessfulFetch = false

    fun search(title: String, artist: String, album: String?): DesktopCanvasArtwork? {
        val wantTitle = title.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        val hit = manifest().firstOrNull { item ->
            item.title.normalizeForMatch() == wantTitle && item.artist.normalizeForMatch() == wantArtist
        } ?: return null
        val url = CommunityCanvasIndex.mediaUrl(hit.videoId) ?: return null
        return DesktopCanvasArtwork(url = url, title = title, artist = artist, album = album)
    }

    /** The verified index schema contains track keys only, so there is no safe album lookup. */
    @Suppress("UNUSED_PARAMETER")
    fun searchAlbum(album: String, artist: String): DesktopCanvasArtwork? = null

    fun checkAvailability(): String {
        manifest(force = true)
        return availability.value
    }

    @Synchronized
    private fun manifest(force: Boolean = false): List<CommunityCanvasIndex.Item> {
        val now = System.currentTimeMillis()
        if (!force && hasSuccessfulFetch && now - successfulFetchAtMs < TTL_MS) return entries
        if (!force && !hasSuccessfulFetch && now < retryAfterMs) return entries

        val (code, body) = canvasGetWithStatus(CommunityCanvasIndex.INDEX_URL)
        val parsed = if (code in 200..299 && body != null) CommunityCanvasIndex.parse(body) else null
        if (parsed != null) {
            entries = parsed
            successfulFetchAtMs = now
            retryAfterMs = 0L
            hasSuccessfulFetch = true
            availability.value = "Available · ${parsed.size} tracks"
            return entries
        }

        retryAfterMs = now + RETRY_MS
        hasSuccessfulFetch = false
        availability.value = CommunityCanvasIndex.availabilityStatus(code, parsed)
        return entries
    }
}
