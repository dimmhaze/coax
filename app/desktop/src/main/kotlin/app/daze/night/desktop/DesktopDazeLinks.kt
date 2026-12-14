package app.daze.night.desktop

import java.net.URI

/**
 * Links to music in daze, the phone's and the site's: `https://coax.site/open/<kind>/<id>` opens the
 * app when it is installed and offers the installer when not, and `daze://open/<kind>/<id>` is what
 * that page hands to the app. Nothing here points at YouTube Music.
 */
internal object DesktopDazeLinks {
    const val ORIGIN = "https://coax.site"
    const val SCHEME = "daze"

    enum class Kind { SONG, ALBUM, ARTIST, PLAYLIST, BROWSE }

    data class Target(val kind: Kind, val id: String)

    fun song(videoId: String) = "$ORIGIN/open/song/$videoId"

    /** A release or page by browse id, routed the way the phone's share does. */
    fun browse(browseId: String, playlist: Boolean = false): String = when {
        playlist || browseId.startsWith("VL") -> "$ORIGIN/open/playlist/${browseId.removePrefix("VL")}"
        browseId.startsWith("MPREb_") -> "$ORIGIN/open/album/$browseId"
        browseId.startsWith("UC") -> "$ORIGIN/open/artist/$browseId"
        else -> "$ORIGIN/open/browse/$browseId"
    }

    private val PATH = Regex("^/open/(song|album|artist|playlist|browse)/([A-Za-z0-9_-]{1,200})$")
    private val APP_PATH = Regex("^/(song|album|artist|playlist|browse)/([A-Za-z0-9_-]{1,200})$")

    /**
     * What a `daze://open/...` or `https://coax.site/open/...` link points at, held to the same rules
     * as the site's link-targets.mjs; anything else is null.
     */
    fun parse(link: String): Target? {
        val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return null
        if (uri.userInfo != null) return null
        val match = when {
            uri.scheme == SCHEME && uri.host == "open" -> APP_PATH.matchEntire(uri.path.orEmpty())
            uri.scheme == "https" && uri.host == "coax.site" && uri.port == -1 -> PATH.matchEntire(uri.path.orEmpty())
            else -> null
        } ?: return null
        val (kindName, raw) = match.destructured
        val kind = Kind.valueOf(kindName.uppercase())
        val id = if (kind == Kind.PLAYLIST) raw.removePrefix("VL") else raw
        val valid = when (kind) {
            Kind.SONG -> id.length == 11
            Kind.ALBUM -> id.startsWith("MPREb_")
            Kind.ARTIST -> id.startsWith("UC") && id.length >= 10
            else -> id.isNotEmpty()
        }
        return if (valid) Target(kind, id) else null
    }
}
