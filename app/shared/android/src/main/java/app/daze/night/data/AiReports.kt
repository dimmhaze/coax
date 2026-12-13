package app.daze.night.data

import android.content.Context
import app.daze.night.data.model.Song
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

    /** Hides the song and its artist, since AI music usually comes from whole AI-made artist pages. */
    fun report(song: Song) = save(_ids.value + listOfNotNull(song.videoId, song.artistId))

    fun clear() = save(emptySet())

    private fun save(next: Set<String>) {
        _ids.value = next
        prefs()?.edit()?.putStringSet(KEY, next)?.apply()
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
