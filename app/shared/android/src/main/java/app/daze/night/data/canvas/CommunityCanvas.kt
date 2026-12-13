package app.daze.night.data.canvas

import app.daze.night.data.DebugLog as Log
import kotlinx.coroutines.flow.MutableStateFlow

/** Playback lookup for the Daze Community Canvas index. No account credentials are sent here. */
object CommunityCanvas {

    private const val TAG = "CommunityCanvas"
    private const val TTL_MS = 30L * 60 * 1000
    private const val RETRY_MS = 2L * 60 * 1000

    val availability = MutableStateFlow("Not checked")

    @Volatile private var entries = emptyList<CommunityCanvasIndex.Item>()
    @Volatile private var successfulFetchAtMs = 0L
    @Volatile private var retryAfterMs = 0L
    @Volatile private var hasSuccessfulFetch = false

    fun search(title: String, artist: String, album: String?): CanvasArtwork? {
        val wantTitle = title.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        val hit = manifest().firstOrNull { item ->
            item.title.normalizeForMatch() == wantTitle &&
                item.artist.normalizeForMatch() == wantArtist
        } ?: return null
        val url = CommunityCanvasIndex.mediaUrl(hit.videoId) ?: return null
        // This contract is track-only; the index carries no album metadata to validate.
        return CanvasArtwork(url = url, title = title, artist = artist, album = album)
    }

    /** The current Daze index has no album-key schema, so album-level matches are unsupported. */
    fun searchAlbum(album: String, artist: String): CanvasArtwork? = null

    fun checkAvailability(): String {
        manifest(force = true)
        return availability.value
    }

    @Synchronized
    private fun manifest(force: Boolean = false): List<CommunityCanvasIndex.Item> {
        val now = System.currentTimeMillis()
        if (!force && hasSuccessfulFetch && now - successfulFetchAtMs < TTL_MS) return entries
        if (!force && !hasSuccessfulFetch && now < retryAfterMs) return entries

        val (code, body) = canvasGetWithStatus(
            CommunityCanvasIndex.INDEX_URL,
            mapOf("User-Agent" to CANVAS_UA),
        )
        val parsed = if (code in 200..299 && body != null) CommunityCanvasIndex.parse(body) else null
        if (parsed != null) {
            entries = parsed
            successfulFetchAtMs = now
            retryAfterMs = 0L
            hasSuccessfulFetch = true
            availability.value = "Available · ${parsed.size} tracks"
            Log.d(TAG, "Daze index holds ${parsed.size} tracks")
            return entries
        }

        retryAfterMs = now + RETRY_MS
        hasSuccessfulFetch = false
        availability.value = CommunityCanvasIndex.availabilityStatus(code, parsed)
        Log.d(TAG, "Daze index unavailable ($code); keeping ${entries.size} stale tracks")
        return entries
    }
}
