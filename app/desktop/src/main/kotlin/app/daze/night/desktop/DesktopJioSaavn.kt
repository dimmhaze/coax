package app.daze.night.desktop

import app.daze.night.data.model.SearchResult
import app.daze.night.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** Small JVM implementation of the optional JioSaavn catalogue and stream used on Android. */
internal object DesktopJioSaavn {
    private const val BASE = "https://www.jiosaavn.com/api.php"
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false }

    suspend fun search(query: String, limit: Int): List<SearchResult> {
        if (query.isBlank()) return emptyList()
        return runCatching {
            val response = get(
                mapOf(
                    "__call" to "search.getResults", "_format" to "json", "_marker" to "0",
                    "api_version" to "4", "ctx" to "android", "q" to query, "p" to "1", "n" to "10",
                ),
            )
            if (response.statusCode() !in 200..299) return emptyList()
            json.decodeFromString<RawSearch>(response.body()).results
                .sortedByDescending(RawSong::explicit)
                .take(limit)
                .mapNotNull(::toSearchResult)
        }.getOrDefault(emptyList())
    }

    suspend fun stream(songId: String): DesktopStream? {
        if (songId.isBlank()) return null
        val response = get(
            mapOf(
                "__call" to "song.getDetails", "_format" to "json", "_marker" to "0",
                "api_version" to "4", "ctx" to "android", "pids" to songId,
            ),
        )
        if (response.statusCode() !in 200..299) return null
        val root = json.parseToJsonElement(response.body()) as? JsonObject ?: return null
        val element = (root["songs"] as? JsonArray)?.firstOrNull() ?: root.values.firstOrNull { it is JsonObject }
            ?: return null
        val raw = json.decodeFromJsonElement<RawSong>(element)
        val decrypted = decrypt(raw.moreInfo.encryptedMediaUrl)
        if (decrypted.isBlank()) return null
        val rendition = Regex("_(48|96|160|320)\\.(mp4|aac|mp3)(?=[?#]|$)", RegexOption.IGNORE_CASE).find(decrypted)
        val kbps = rendition?.groupValues?.get(1)?.toIntOrNull()
        val url = if (rendition != null && raw.moreInfo.has320.equals("true", true)) {
            decrypted.replaceRange(rendition.range, "_320.${rendition.groupValues[2]}")
        } else decrypted
        if (kbps != null && kbps <= 96) return null
        return DesktopStream(url, DesktopStreamFormat(codec = "mp4", kbps = if (raw.moreInfo.has320.equals("true", true)) 320 else kbps), sourceId = "jiosaavn")
    }

    private fun toSearchResult(raw: RawSong): SearchResult.Track? {
        val title = raw.title.trim().takeIf(String::isNotBlank) ?: return null
        val id = raw.id.trim().takeIf(String::isNotBlank) ?: return null
        val artists = raw.moreInfo.artistMap.primaryArtists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }
        val image = raw.image.replace(Regex("150x150|50x50"), "500x500").replace(Regex("^http://"), "https://")
        val seconds = raw.moreInfo.duration.toIntOrNull()
        return SearchResult.Track(
            Song(
                videoId = "jiosaavn:$id",
                title = title,
                artist = artists,
                albumName = raw.moreInfo.album.ifBlank { null },
                thumbnailUrl = image.ifBlank { null },
                durationText = seconds?.let { "%d:%02d".format(it / 60, it % 60) },
                sourceQuality = "HIGH",
                isExplicit = raw.explicit,
            ),
        )
    }

    private suspend fun get(parameters: Map<String, String>): HttpResponse<String> = withContext(Dispatchers.IO) {
        val query = parameters.entries.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        val request = HttpRequest.newBuilder(URI.create("$BASE?$query"))
            .timeout(Duration.ofSeconds(8))
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/134.0 Safari/537.36")
            .header("Accept-Language", "en-IN,en;q=0.9")
            .header("Cookie", "explicit_content=1")
            .GET()
            .build()
        client.send(request, HttpResponse.BodyHandlers.ofString())
    }

    private fun encode(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private fun decrypt(encoded: String): String = runCatching {
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("38346591".toByteArray(StandardCharsets.UTF_8), "DES"))
        String(cipher.doFinal(Base64.getDecoder().decode(encoded)), StandardCharsets.UTF_8).trim()
    }.getOrDefault("")

    @Serializable private data class RawSearch(val results: List<RawSong> = emptyList())
    @Serializable private data class RawSong(
        val id: String = "",
        val title: String = "",
        val image: String = "",
        @SerialName("explicit_content") val explicitContent: String = "",
        @SerialName("more_info") val moreInfo: RawMoreInfo = RawMoreInfo(),
    ) {
        val explicit: Boolean get() = explicitContent == "1" || explicitContent.equals("true", true)
    }
    @Serializable private data class RawMoreInfo(
        val album: String = "",
        @SerialName("encrypted_media_url") val encryptedMediaUrl: String = "",
        val duration: String = "",
        @SerialName("320kbps") val has320: String = "",
        @SerialName("artistMap") val artistMap: RawArtistMap = RawArtistMap(),
    )
    @Serializable private data class RawArtistMap(@SerialName("primary_artists") val primaryArtists: List<RawArtist> = emptyList())
    @Serializable private data class RawArtist(val name: String = "")
}
