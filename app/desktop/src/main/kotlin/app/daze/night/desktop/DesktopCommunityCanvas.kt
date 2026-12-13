package app.daze.night.desktop

import app.daze.night.data.canvas.normalizeForMatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The phone's community canvas list (CommunityCanvas.kt): one manifest of hand-picked clips,
 * tried after Apple Music and Tidal, as on Android.
 */
internal object DesktopCommunityCanvas {
    private const val MANIFEST = "https://vivimusicanvas.mkmdevilmi.workers.dev/canvas.json"
    private const val TTL_MS = 30L * 60 * 1000
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class Entry(val song: String, val artist: String, val album: String, val url: String)

    @Volatile private var entries: List<Entry> = emptyList()
    @Volatile private var fetchedAtMs = 0L

    fun search(title: String, artist: String, album: String?): DesktopCanvasArtwork? {
        val wantTitle = title.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        val wantAlbum = album?.normalizeForMatch()
        val hit = manifest().firstOrNull { entry ->
            val song = entry.song.normalizeForMatch()
            val credited = entry.artist.normalizeForMatch()
            val listed = entry.album.normalizeForMatch()
            song.isNotBlank() && (wantTitle.contains(song) || song.contains(wantTitle)) &&
                credited.isNotBlank() && (wantArtist.contains(credited) || credited.contains(wantArtist)) &&
                (listed.isBlank() || wantAlbum.isNullOrBlank() || listed == wantAlbum)
        } ?: return null
        return DesktopCanvasArtwork(url = hit.url, title = hit.song, artist = hit.artist, album = hit.album.ifBlank { null })
    }

    fun searchAlbum(album: String, artist: String): DesktopCanvasArtwork? {
        val wantAlbum = album.normalizeForMatch()
        val wantArtist = artist.normalizeForMatch()
        if (wantAlbum.isBlank()) return null
        val hit = manifest().firstOrNull { entry ->
            val credited = entry.artist.normalizeForMatch()
            entry.album.normalizeForMatch() == wantAlbum && credited.isNotBlank() &&
                (wantArtist.contains(credited) || credited.contains(wantArtist))
        } ?: return null
        return DesktopCanvasArtwork(url = hit.url, title = hit.album, artist = hit.artist, album = hit.album)
    }

    @Synchronized
    private fun manifest(): List<Entry> {
        val now = System.currentTimeMillis()
        if (entries.isNotEmpty() && now - fetchedAtMs < TTL_MS) return entries
        val parsed = canvasGet(MANIFEST)?.let { body ->
            runCatching {
                json.parseToJsonElement(body).jsonObject["items"]?.jsonArray?.mapNotNull { item ->
                    val obj = item.jsonObject
                    Entry(
                        song = obj["song"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        artist = obj["artist"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        album = obj["album"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    )
                }
            }.getOrNull()
        }.orEmpty()
        if (parsed.isNotEmpty()) entries = parsed
        // A failed fetch waits out the same TTL rather than retrying per track.
        fetchedAtMs = now
        return entries
    }
}
