package app.daze.night.data

import android.content.Context
import app.daze.night.data.model.Song
import app.daze.night.data.model.reportedArtistKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Songs and artists this user reported as AI music. Kept on the device only and hidden everywhere. */
object AiReports {
    private const val PREFS = "daze_ai_reports"
    private const val KEY = "ids"
    private var appContext: Context? = null
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids

    fun init(context: Context) {
        appContext = context.applicationContext
        _ids.value = prefs()?.getStringSet(KEY, emptySet()).orEmpty().toSet()
    }

    /** Blacklists the song's whole (main) artist: AI music comes from AI-made artist pages, not one-off songs. */
    fun report(song: Song) {
        val artist = song.artists.firstOrNull()?.name ?: song.artist.split(",").first()
        save(_ids.value + listOfNotNull(song.videoId, song.artistId, song.artists.firstOrNull()?.browseId) + reportedArtistKey(artist))
    }

    fun reportArtist(browseId: String, name: String) = save(_ids.value + browseId + reportedArtistKey(name))

    fun clear() = save(emptySet())

    private fun save(next: Set<String>) {
        _ids.value = next
        prefs()?.edit()?.putStringSet(KEY, next)?.apply()
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
