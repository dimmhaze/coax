package app.daze.night.data.canvas

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Contract shared by the Daze Community Canvas uploader and its playback clients. */
object CommunityCanvasIndex {
    const val BASE_URL = "https://canvas.coax.site"
    const val INDEX_URL = "$BASE_URL/index.json"

    data class Item(val title: String, val artist: String, val videoId: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val youtubeId = Regex("^[A-Za-z0-9_-]{11}$")

    /** Parses `{ "normalized title|artist": "youtubeVideoId" }` and rejects unsafe entries. */
    fun parse(body: String): List<Item>? = runCatching {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        root.mapNotNull { (key, value) ->
            val separator = key.lastIndexOf('|')
            if (separator <= 0 || separator == key.lastIndex) return@mapNotNull null
            val title = key.substring(0, separator).trim()
            val artist = key.substring(separator + 1).trim()
            val id = (value as? JsonPrimitive)?.contentOrNull?.trim() ?: return@mapNotNull null
            if (title.isBlank() || artist.isBlank() || !youtubeId.matches(id)) return@mapNotNull null
            Item(title, artist, id)
        }
    }.getOrNull()

    fun mediaUrl(videoId: String): String? =
        videoId.takeIf(youtubeId::matches)?.let { "$BASE_URL/$it.mp4" }

    fun availabilityStatus(httpCode: Int, parsed: List<Item>?): String = when {
        httpCode in 200..299 && parsed != null -> "Available · ${parsed.size} tracks"
        httpCode < 0 -> "Unavailable · network request failed"
        httpCode !in 200..299 -> "Unavailable · HTTP $httpCode"
        else -> "Unavailable · invalid index response"
    }
}
