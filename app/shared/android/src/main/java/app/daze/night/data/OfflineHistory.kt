package app.daze.night.data

import android.content.Context
import android.content.SharedPreferences
import app.daze.night.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

object OfflineHistory {
    private const val PREFS = "coax_offline_history"
    private const val KEY_SONGS = "songs"
    private const val MAX_SONGS = 500

    private var prefs: SharedPreferences? = null
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _songs.value = load()
    }

    fun record(song: Song) {
        if (song.videoId.isBlank()) return
        if (_songs.value.firstOrNull()?.videoId == song.videoId) return
        publish(listOf(song.copy(feedbackToken = null)) + _songs.value.filterNot { it.videoId == song.videoId })
    }

    fun remove(videoId: String) {
        publish(_songs.value.filterNot { it.videoId == videoId })
    }

    private fun publish(songs: List<Song>) {
        val next = songs.take(MAX_SONGS)
        _songs.value = next
        val array = JSONArray()
        next.forEach { array.put(it.toJson()) }
        prefs?.edit()?.putString(KEY_SONGS, array.toString())?.apply()
    }

    private fun load(): List<Song> {
        val raw = prefs?.getString(KEY_SONGS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optJSONObject(index)?.toSong() }
        }.getOrDefault(emptyList())
    }

    private fun Song.toJson() = JSONObject().apply {
        put("videoId", videoId)
        put("title", title)
        put("artist", artist)
        putOpt("thumbnailUrl", thumbnailUrl)
        putOpt("durationText", durationText)
        putOpt("artistId", artistId)
        putOpt("albumId", albumId)
        putOpt("albumName", albumName)
        putOpt("localUri", localUri)
        putOpt("localPath", localPath)
        put("isVideo", isVideo)
        putOpt("isExplicit", isExplicit)
    }

    private fun JSONObject.toSong(): Song? {
        fun text(key: String): String? = optString(key).takeIf { it.isNotBlank() && it != "null" }
        val videoId = text("videoId") ?: return null
        return Song(
            videoId = videoId,
            title = optString("title"),
            artist = optString("artist"),
            thumbnailUrl = text("thumbnailUrl"),
            durationText = text("durationText"),
            artistId = text("artistId"),
            albumId = text("albumId"),
            albumName = text("albumName"),
            localUri = text("localUri"),
            localPath = text("localPath"),
            isVideo = optBoolean("isVideo"),
            isExplicit = if (has("isExplicit") && !isNull("isExplicit")) optBoolean("isExplicit") else null,
        )
    }
}
