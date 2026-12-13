package app.daze.night.desktop

import app.daze.night.data.model.Song
import app.daze.night.data.model.reportedArtistKey
import app.daze.night.data.model.reportsArtistIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.prefs.Preferences

/** The phone's AiReports: songs and artists reported as AI music, kept on this computer and hidden everywhere. */
internal object DesktopAiReports {
    private const val KEY = "ai_reports"
    private val prefs = Preferences.userRoot().node("app.daze.night.desktop")
    private val _ids = MutableStateFlow(prefs.get(KEY, "").split('\n').filter(String::isNotBlank).toSet())
    val ids: StateFlow<Set<String>> = _ids

    /** Blacklists the song's whole (main) artist: AI music comes from AI-made artist pages, not one-off songs. */
    fun report(song: Song) {
        val artist = song.artists.firstOrNull()?.name ?: song.artist.split(",").first()
        save(_ids.value + listOfNotNull(song.videoId, song.artistId, song.artists.firstOrNull()?.browseId) + reportedArtistKey(artist))
    }

    fun isReported(song: Song, ids: Set<String> = _ids.value): Boolean =
        song.videoId in ids || song.artistId in ids || ids.reportsArtistIn(song.artist)

    fun clear() = save(emptySet())

    private fun save(next: Set<String>) {
        _ids.value = next
        prefs.put(KEY, next.joinToString("\n"))
    }
}
