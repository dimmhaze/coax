package app.daze.night.data

object LibraryMerge {
    data class Mark(val liked: Boolean, val at: Long)

    data class Playlist(val id: String, val title: String, val songIds: List<String>, val updatedAt: Long?)

    fun likes(local: Map<String, Mark>, remote: Map<String, Mark>): Map<String, Mark> {
        val out = HashMap(local)
        for ((key, mark) in remote) {
            val mine = out[key]
            if (mine == null || mark.at > mine.at) out[key] = mark
        }
        return out
    }

    fun playlists(local: List<Playlist>, remote: List<Playlist>, deleted: Map<String, Long>): List<Playlist> {
        val byId = LinkedHashMap<String, Playlist>()
        local.forEach { byId[it.id] = it }
        for (theirs in remote) {
            val mine = byId[theirs.id]
            byId[theirs.id] = when {
                mine == null -> theirs
                theirs.updatedAt == null -> mine.copy(songIds = mine.songIds + theirs.songIds.filter { it !in mine.songIds })
                theirs.updatedAt > (mine.updatedAt ?: 0L) -> theirs
                else -> mine
            }
        }
        return byId.values.filter { p ->
            val gone = deleted[p.id] ?: return@filter true
            (p.updatedAt ?: 0L) > gone
        }
    }
}
