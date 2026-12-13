package app.daze.night.desktop

import app.daze.night.data.AppleArtistPhotos
import app.daze.night.data.AppleCatalogue
import app.daze.night.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

internal data class DesktopArtistArt(
    val heroUrl: String,
    val logoUrl: String?,
    val logoAspect: Float,
    val videoUrl: String?,
    val background: Int,
    val accent: Int,
    val keyColor: Int?,
)

/** Apple artist artwork, accepted only after the artist identity shares catalog titles with YouTube. */
internal object DesktopAppleArtistArtRepository {
    private const val CACHE_SIZE = 64
    private const val HERO_WIDTH = 1200
    private const val LOGO_WIDTH = 1000
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36"

    private class Entry(val art: DesktopArtistArt?)
    private val cache = object : LinkedHashMap<String, Entry>(CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) = size > CACHE_SIZE
    }
    private val _updates = MutableStateFlow(0)
    val updates = _updates

    fun cached(browseId: String): DesktopArtistArt? = synchronized(cache) { cache[browseId] }?.art

    suspend fun artFor(
        browseId: String,
        artistName: String,
        catalogue: suspend () -> Collection<String>,
    ): DesktopArtistArt? {
        val key = browseId.ifBlank { AppleCatalogue.matchKey(artistName) }
        synchronized(cache) { cache[key]?.let { return it.art } }
        val titles = AppleCatalogue.keys(runCatching { catalogue() }.getOrDefault(emptyList()))
        if (titles.isEmpty()) return null

        val result = withContext(Dispatchers.IO) {
            runCatching { lookup(artistName, titles) }
                .onFailure { DesktopTrackLog.log("artist art: lookup failed for $artistName: ${it.message}") }
                .getOrNull()
        } ?: return null
        synchronized(cache) { cache[key] = Entry(result) }
        _updates.value++
        return result
    }

    private suspend fun lookup(artistName: String, titles: Set<String>): DesktopArtistArt? {
        val term = URLEncoder.encode(artistName, Charsets.UTF_8)
        val body = get("https://itunes.apple.com/search?term=$term&entity=musicArtist&limit=5") ?: return null
        val results = runCatching { json.parseToJsonElement(body).jsonObject["results"]?.jsonArray }.getOrNull()
            ?: return null
        for (result in results) {
            val record = runCatching { result.jsonObject }.getOrNull() ?: continue
            if (record.string("artistName")?.let(AppleCatalogue::matchKey) != AppleCatalogue.matchKey(artistName)) continue
            if (record.string("artistLinkUrl")?.startsWith("https://music.apple.com/") != true) continue
            val id = record.string("artistId")?.toLongOrNull() ?: continue
            if (!AppleCatalogue.sharesTitles(id, titles)) {
                DesktopTrackLog.log("artist art: Apple ${record.string("artistName")} ($id) shares no catalog titles")
                continue
            }
            val pageUrl = record.string("artistLinkUrl")?.substringBefore('?') ?: continue
            parse(get(pageUrl).orEmpty())?.let { return it }
        }

        // The older photo resolver has the same identity guard and is a valid static fallback if a
        // profile page has no serialized hero header in the current Apple markup.
        val photo = AppleArtistPhotos.photoFor(artistName) { titles } ?: return null
        return DesktopArtistArt(
            heroUrl = photo,
            logoUrl = null,
            logoAspect = 1f,
            videoUrl = null,
            background = 0xFF161616.toInt(),
            accent = 0xFFE5E5E5.toInt(),
            keyColor = null,
        )
    }

    private fun get(url: String): String? = runCatching {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        Http.client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body.string() else null
        }
    }.getOrNull()

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    internal fun parse(html: String): DesktopArtistArt? = DesktopAppleArtistArtParser.parse(
        html,
        heroWidth = HERO_WIDTH,
        logoWidth = LOGO_WIDTH,
    )
}

internal object DesktopAppleArtistArtParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val marker = Regex("id\\s*=\\s*['\"]serialized-server-data['\"]")

    fun parse(html: String, heroWidth: Int = 1200, logoWidth: Int = 1000): DesktopArtistArt? {
        val match = marker.find(html) ?: return null
        val start = html.indexOf('>', match.range.last) + 1
        val end = html.indexOf("</script>", start, ignoreCase = true)
        if (start <= 0 || end < 0) return null
        val root = runCatching { json.parseToJsonElement(html.substring(start, end)) }.getOrNull() ?: return null
        val header = findHeader(root) ?: return null
        val logo = header.obj("artistLogo")?.obj("dictionary")
        val hero = (header.obj("artwork") ?: header.obj("colorBackdropArtwork"))?.obj("dictionary") ?: return null

        val heroW = hero.int("width")?.takeIf { it > 0 } ?: return null
        val heroH = hero.int("height")?.takeIf { it > 0 } ?: return null
        val heroUrl = hero.string("url")?.fill(heroWidth, (heroWidth.toLong() * heroH / heroW).toInt(), "jpg") ?: return null

        val logoW = logo?.int("width") ?: 0
        val logoH = logo?.int("height") ?: 0
        val logoUrl = if (logo != null && logoW > 0 && logoH > 0) {
            logo.string("url")?.fill(logoWidth, (logoWidth.toLong() * logoH / logoW).toInt(), "png")
        } else null
        val video = header.obj("videoArtwork")?.obj("dictionary")
            ?.obj("motionArtistSquare1x1")?.obj("dictionary")?.string("video")
            ?.takeIf { it.startsWith("https://") }
        val colors = if (video != null) {
            header.obj("videoArtwork")?.obj("dictionary")?.obj("motionArtistSquare1x1")
                ?.obj("dictionary")?.obj("previewFrame") ?: hero
        } else hero
        val background = colors.string("bgColor").toArgb()
            ?: hero.string("bgColor").toArgb()
            ?: 0xFF161616.toInt()
        val accent = colors.string("textColor1").toArgb() ?: background

        return DesktopArtistArt(
            heroUrl = heroUrl,
            logoUrl = logoUrl,
            logoAspect = if (logoUrl != null) logoW.toFloat() / logoH else 1f,
            videoUrl = video,
            background = background,
            accent = accent,
            keyColor = header.string("keyColor").toArgb(),
        )
    }

    private fun findHeader(element: JsonElement): JsonObject? = when (element) {
        is JsonObject -> {
            if ("artistLogo" in element) element
            else element.values.firstNotNullOfOrNull(::findHeader)
        }
        is JsonArray -> element.firstNotNullOfOrNull(::findHeader)
        else -> null
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

    private fun String?.toArgb(): Int? {
        val raw = this?.removePrefix("#") ?: return null
        if (raw.length != 6) return null
        return raw.toLongOrNull(16)?.toInt()?.or(0xFF000000.toInt())
    }

    private fun String.fill(width: Int, height: Int, format: String): String? {
        if (isBlank() || "{w}" !in this || width <= 0 || height <= 0) return null
        return replace("{w}", width.toString())
            .replace("{h}", height.toString())
            .replace("{c}", "bb")
            .replace("{f}", format)
            .takeIf { it.startsWith("https://") }
    }
}
