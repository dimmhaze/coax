package app.daze.night.data

import android.content.Context
import android.content.SharedPreferences
import app.daze.night.data.model.Song
import app.daze.night.data.model.LikeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

val Song.libraryKey: String get() = localUri ?: videoId

data class OfflinePlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val updatedAt: Long = 0L,
) {
    val browseId: String get() = OfflinePlaylists.PREFIX + id
    val isLiked: Boolean get() = id == OfflinePlaylists.LIKED_ID
}

object OfflinePlaylists {
    const val PREFIX = "local:offline:"
    const val LIKED_ID = "liked"

    private const val PREF_NAME = "daze_offline_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private val lock = Any()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var likedTitle = "Liked songs"

    private val _playlists = MutableStateFlow(listOf(OfflinePlaylist(LIKED_ID, likedTitle, emptyList())))
    val playlists: StateFlow<List<OfflinePlaylist>> = _playlists.asStateFlow()

    private var marks: Map<String, LibraryMerge.Mark> = emptyMap()

    private var deleted: Map<String, Long> = emptyMap()

    private val _liked = MutableStateFlow<Set<String>>(emptySet())

    val liked: StateFlow<Set<String>> = _liked.asStateFlow()

    private val _ratings = MutableStateFlow<Map<String, LikeStatus>>(emptyMap())
    val ratings: StateFlow<Map<String, LikeStatus>> = _ratings.asStateFlow()

    fun init(context: Context, likedTitle: String) {
        if (this::prefs.isInitialized) return
        this.likedTitle = likedTitle
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        publish(load())
        io.launch {
            combine(playlists, ratings) { list, _ -> list }
                .drop(1)
                .conflate()
                .collect { persist(it) }
        }
    }

    fun isOfflinePlaylist(browseId: String?): Boolean = browseId?.startsWith(PREFIX) == true

    fun isLikedPage(browseId: String?): Boolean = browseId == PREFIX + LIKED_ID

    fun get(browseId: String?): OfflinePlaylist? {
        val id = browseId?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        return _playlists.value.firstOrNull { it.id == id }
    }

    fun isLiked(song: Song): Boolean = song.libraryKey in _liked.value

    fun rating(videoId: String): LikeStatus = _ratings.value[videoId] ?: LikeStatus.INDIFFERENT

    fun setRating(song: Song?, videoId: String, status: LikeStatus) {
        val key = song?.libraryKey ?: videoId
        val current = rating(videoId)
        val isInLikedSongs = key in _liked.value
        if (current == status && videoId in _ratings.value &&
            ((status == LikeStatus.LIKE && isInLikedSongs) || (status != LikeStatus.LIKE && !isInLikedSongs))
        ) return

        _ratings.value = _ratings.value.toMutableMap().apply {
            put(videoId, status)
        }
        mutate { list ->
            list.map { playlist ->
                if (!playlist.isLiked) return@map playlist
                val rest = playlist.songs.filterNot { it.libraryKey == key }
                val likedSong = song?.stored() ?: playlist.songs.firstOrNull { it.libraryKey == key }
                when (status) {
                    LikeStatus.LIKE -> playlist.copy(songs = listOfNotNull(likedSong) + rest)
                    LikeStatus.DISLIKE, LikeStatus.INDIFFERENT -> playlist.copy(songs = rest)
                }
            }
        }
    }

    fun toggleLike(song: Song): Boolean {
        val nowLiked = rating(song.videoId) != LikeStatus.LIKE && !isLiked(song)
        setRating(song, song.videoId, if (nowLiked) LikeStatus.LIKE else LikeStatus.INDIFFERENT)
        return nowLiked
    }

    fun create(title: String, songs: List<Song> = emptyList()): OfflinePlaylist {
        val playlist = OfflinePlaylist(
            id = "p" + System.currentTimeMillis().toString(36),
            title = title.trim(),
            songs = songs.distinctBy { it.libraryKey }.map { it.stored() },
        )
        mutate { it + playlist }
        return playlist
    }

    class AddResult(val added: Int, val alreadyThere: Int)

    fun add(ids: Collection<String>, songs: List<Song>): AddResult {
        val incoming = songs.distinctBy { it.libraryKey }
        var added = 0
        var alreadyThere = 0
        mutate { list ->
            list.map { playlist ->
                if (playlist.id !in ids) return@map playlist
                val known = playlist.songs.mapTo(HashSet()) { it.libraryKey }
                val fresh = incoming.filter { known.add(it.libraryKey) }.map { it.stored() }
                if (fresh.isEmpty()) {
                    alreadyThere++
                    return@map playlist
                }
                added++
                playlist.copy(songs = if (playlist.isLiked) fresh + playlist.songs else playlist.songs + fresh)
            }
        }
        return AddResult(added, alreadyThere)
    }

    fun remove(browseId: String, song: Song) {
        val id = browseId.removePrefix(PREFIX)
        val key = song.libraryKey
        mutate { list ->
            list.map { if (it.id == id) it.copy(songs = it.songs.filterNot { s -> s.libraryKey == key }) else it }
        }
    }

    fun rename(browseId: String, title: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID || title.isBlank()) return
        mutate { list -> list.map { if (it.id == id) it.copy(title = title.trim()) else it } }
    }

    fun delete(browseId: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID) return
        synchronized(lock) { deleted = deleted + (id to System.currentTimeMillis()) }
        mutate { list -> list.filterNot { it.id == id } }
    }

    private inline fun mutate(change: (List<OfflinePlaylist>) -> List<OfflinePlaylist>) {
        synchronized(lock) {
            val before = _playlists.value
            val now = System.currentTimeMillis()
            val byId = before.associateBy { it.id }
            val after = change(before).map { p -> if (byId[p.id] === p) p else p.copy(updatedAt = now) }
            val wasLiked = _liked.value
            val isLiked = after.firstOrNull { it.isLiked }?.songs?.mapTo(HashSet()) { it.libraryKey } ?: emptySet<String>()
            val flips = (wasLiked - isLiked).associateWith { LibraryMerge.Mark(false, now) } +
                (isLiked - wasLiked).associateWith { LibraryMerge.Mark(true, now) }
            if (flips.isNotEmpty()) marks = marks + flips
            publish(after)
        }
    }

    fun exportMarks(): Map<String, LibraryMerge.Mark> = synchronized(lock) { marks }

    fun applyRemote(
        remoteMarks: Map<String, LibraryMerge.Mark>,
        remotePlaylists: List<LibraryMerge.Playlist>,
        songs: Map<String, Song>,
    ) {
        synchronized(lock) {
            val current = _playlists.value
            val known = HashMap<String, Song>()
            current.forEach { p -> p.songs.forEach { known[it.libraryKey] = it } }
            songs.forEach { (k, v) -> known.putIfAbsent(k, v) }

            val mergedMarks = LibraryMerge.likes(marks, remoteMarks)
            val likedKeys = mergedMarks.filterValues { it.liked }.entries.sortedByDescending { it.value.at }.map { it.key }
            val liked = current.first { it.isLiked }.copy(songs = likedKeys.mapNotNull { known[it] })
            val mergedRatings = _ratings.value.toMutableMap()
            mergedMarks.forEach { (id, mark) ->
                if (id !in mergedRatings) {
                    if (mark.liked) mergedRatings[id] = LikeStatus.LIKE
                    else mergedRatings[id] = LikeStatus.INDIFFERENT
                }
            }

            val local = current.filterNot { it.isLiked }.map { LibraryMerge.Playlist(it.id, it.title, it.songs.map { s -> s.libraryKey }, it.updatedAt) }
            val titles = current.associateBy { it.id }
            val mergedLists = LibraryMerge.playlists(local, remotePlaylists, deleted).map { m ->
                OfflinePlaylist(
                    id = m.id,
                    title = m.title,
                    songs = m.songIds.mapNotNull { known[it] },
                    updatedAt = m.updatedAt ?: titles[m.id]?.updatedAt ?: 0L,
                )
            }
            marks = mergedMarks
            _ratings.value = mergedRatings
            publish(listOf(liked) + mergedLists)
        }
    }

    private fun publish(list: List<OfflinePlaylist>) {
        val liked = list.firstOrNull { it.isLiked } ?: OfflinePlaylist(LIKED_ID, likedTitle, emptyList())
        val ordered = listOf(liked.copy(title = likedTitle)) + list.filterNot { it.isLiked }
        _playlists.value = ordered
        _liked.value = liked.songs.mapTo(HashSet()) { it.libraryKey }
    }

    private fun Song.stored(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        localUri = localUri,
        localPath = localPath,
        localDateAddedSeconds = localDateAddedSeconds,
        localDateModifiedSeconds = localDateModifiedSeconds,
        trackNumber = trackNumber,
    )

    private fun load(): List<OfflinePlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val root = raw.trimStart().takeIf { it.startsWith("{") }?.let { JSONObject(it) }
            val array = root?.getJSONArray("playlists") ?: JSONArray(raw)
            root?.optJSONObject("marks")?.let { m ->
                marks = m.keys().asSequence().associateWith { k -> m.getJSONObject(k).let { LibraryMerge.Mark(it.getBoolean("liked"), it.getLong("at")) } }
            }
            root?.optJSONObject("ratings")?.let { r ->
                _ratings.value = r.keys().asSequence().mapNotNull { key ->
                    runCatching { key to LikeStatus.valueOf(r.getString(key)) }.getOrNull()
                }.toMap()
            }
            root?.optJSONObject("deleted")?.let { d -> deleted = d.keys().asSequence().associateWith { d.getLong(it) } }
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val songs = obj.getJSONArray("songs")
                OfflinePlaylist(
                    id = obj.getString("id"),
                    title = obj.optString("title"),
                    songs = (0 until songs.length()).mapNotNull { songFrom(songs.getJSONObject(it)) },
                    updatedAt = obj.optLong("updatedAt", 0L),
                )
            }
        }.getOrElse {
            DebugLog.w("Daze", "Offline playlists unreadable: ${it.message}")
            emptyList()
        }
    }

    private fun persist(list: List<OfflinePlaylist>) {
        runCatching {
            val array = JSONArray()
            list.forEach { playlist ->
                val songs = JSONArray()
                playlist.songs.forEach { songs.put(it.toJson()) }
                array.put(
                    JSONObject()
                        .put("id", playlist.id)
                        .put("title", playlist.title)
                        .put("updatedAt", playlist.updatedAt)
                        .put("songs", songs),
                )
            }
            val markJson = JSONObject()
            exportMarks().forEach { (k, m) -> markJson.put(k, JSONObject().put("liked", m.liked).put("at", m.at)) }
            val deletedJson = JSONObject()
            synchronized(lock) { deleted }.forEach { (k, at) -> deletedJson.put(k, at) }
            val ratingsJson = JSONObject()
            ratings.value.forEach { (id, status) -> ratingsJson.put(id, status.name) }
            val root = JSONObject()
                .put("playlists", array)
                .put("marks", markJson)
                .put("deleted", deletedJson)
                .put("ratings", ratingsJson)
            prefs.edit().putString(KEY_PLAYLISTS, root.toString()).apply()
        }.onFailure { DebugLog.w("Daze", "Offline playlists not saved: ${it.message}") }
    }

    private fun Song.toJson(): JSONObject = JSONObject().apply {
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
        localDateAddedSeconds?.let { put("added", it) }
        localDateModifiedSeconds?.let { put("modified", it) }
        trackNumber?.let { put("track", it) }
    }

    private fun songFrom(obj: JSONObject): Song? {
        fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
        val uri = obj.text("localUri")
        val videoId = obj.text("videoId") ?: uri ?: return null
        return Song(
            videoId = videoId,
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            albumId = obj.text("albumId"),
            albumName = obj.text("albumName"),
            localUri = uri,
            localPath = obj.text("localPath"),
            localDateAddedSeconds = if (obj.has("added")) obj.getLong("added") else null,
            localDateModifiedSeconds = if (obj.has("modified")) obj.getLong("modified") else null,
            trackNumber = if (obj.has("track")) obj.getInt("track") else null,
        )
    }
}

fun OfflinePlaylist.toGroup(): LocalGroup = LocalGroup(
    browseId = browseId,
    title = title,
    subtitle = "",
    thumbnailUrl = if (isLiked) null else songs.firstNotNullOfOrNull { it.thumbnailUrl },
    type = app.daze.night.data.model.BrowseType.PLAYLIST,
    songs = songs,
)
