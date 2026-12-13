package app.daze.night.desktop

import app.daze.night.data.model.Song
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.zip.ZipFile

/** Imports listening history from Convx `.backup` and Metrolist `.zip` database exports. */
internal object DesktopArchiveBackupImporter {
    private const val MAX_DATABASE_BYTES = 256L * 1024L * 1024L
    private val localZone = ZoneId.systemDefault()

    internal fun isSupportedArchive(file: File): Boolean = runCatching {
        ZipFile(file).use { archive ->
            archive.getEntry("song.db")?.let { it.size in 1L..MAX_DATABASE_BYTES } == true
        }
    }.getOrDefault(false)

    internal fun appTag(file: File): String = ZipFile(file).use { archive ->
        if (archive.getEntry("backup.json") != null && archive.getEntry("settings.json") != null) {
            "metrolist"
        } else {
            "convx"
        }
    }

    internal fun read(file: File): List<DesktopListeningStats.Bucket> {
        val database = Files.createTempFile("daze-convx-import-", ".sqlite")
        try {
            ZipFile(file).use { archive ->
                val entry = archive.getEntry("song.db")
                    ?: error("That archive has no listening database")
                require(entry.size in 1L..MAX_DATABASE_BYTES) { "That archive database is too large or empty" }
                archive.getInputStream(entry).use { input ->
                    var copied = 0L
                    Files.newOutputStream(database).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= MAX_DATABASE_BYTES) { "That archive database is too large" }
                            output.write(buffer, 0, count)
                        }
                    }
                    require(copied == entry.size) { "That archive database is incomplete" }
                }
            }

            Class.forName("org.sqlite.JDBC")
            DriverManager.getConnection("jdbc:sqlite:${database.toAbsolutePath()}").use { connection ->
                connection.createStatement().use { it.execute("PRAGMA query_only=ON") }
                val songs = readSongs(connection)
                val buckets = LinkedHashMap<String, DesktopListeningStats.Bucket>()
                val eventMsBySong = HashMap<String, Long>()
                val zone = ZoneId.systemDefault()

                connection.prepareStatement(
                    "SELECT songId, timestamp, playTime FROM event WHERE songId IS NOT NULL",
                ).use { query ->
                    query.executeQuery().use { rows ->
                        while (rows.next()) {
                            val id = rows.getString("songId")?.takeIf(String::isNotBlank) ?: continue
                            val info = songs[id] ?: continue
                            val at = eventInstant(rows.getLong("timestamp")) ?: continue
                            val dateTime = at.atZone(zone)
                            val year = dateTime.year
                            if (year !in 1900..(LocalDate.now(zone).year + 1)) continue
                            val playedMs = rows.getLong("playTime").coerceAtLeast(0L)
                            val month = YearMonth.from(dateTime).toString()
                            val bucket = buckets.getOrPut(month) { DesktopListeningStats.Bucket(month) }
                            val previous = bucket.tracks[id]
                            bucket.tracks[id] = DesktopReplayEntry(
                                song = info.song,
                                listenedMs = (previous?.listenedMs ?: 0L) + playedMs,
                                plays = (previous?.plays ?: 0) + 1,
                            )
                            bucket.hours[dateTime.hour] += playedMs
                            val day = dateTime.toLocalDate().toString()
                            bucket.days[day] = (bucket.days[day] ?: 0L) + playedMs
                            eventMsBySong[id] = (eventMsBySong[id] ?: 0L) + playedMs
                        }
                    }
                }

                val legacy = DesktopListeningStats.Bucket(DesktopListeningStats.LEGACY_MONTH)
                songs.forEach { (id, info) ->
                    val undatedMs = (info.totalPlayTime - (eventMsBySong[id] ?: 0L)).coerceAtLeast(0L)
                    if (undatedMs > 0L) {
                        legacy.tracks[id] = DesktopReplayEntry(
                            song = info.song,
                            listenedMs = undatedMs,
                            plays = 0,
                        )
                    }
                }
                if (legacy.tracks.isNotEmpty()) buckets[legacy.month] = legacy
                return buckets.values.toList()
            }
        } finally {
            Files.deleteIfExists(database)
        }
    }

    private fun readSongs(connection: java.sql.Connection): LinkedHashMap<String, ArchiveSongInfo> {
        val songs = LinkedHashMap<String, ArchiveSong>()
        connection.prepareStatement(
            """
            SELECT s.id, s.title, s.albumId, s.albumName, s.thumbnailUrl, s.totalPlayTime,
                   a.id AS artistId, a.name AS artistName
            FROM song s
            LEFT JOIN song_artist_map sam ON sam.songId = s.id
            LEFT JOIN artist a ON a.id = sam.artistId
            ORDER BY s.id, sam.position
            """.trimIndent(),
        ).use { query ->
            query.executeQuery().use { rows ->
                while (rows.next()) {
                    val id = rows.getString("id")?.takeIf(String::isNotBlank) ?: continue
                    val artistId = rows.getString("artistId")
                    val artistName = rows.getString("artistName")
                    val existing = songs[id]
                    if (existing == null) {
                        songs[id] = ArchiveSong(
                            id = id,
                            title = rows.getString("title").orEmpty(),
                            albumId = rows.getString("albumId"),
                            albumName = rows.getString("albumName"),
                            artwork = rows.getString("thumbnailUrl"),
                            totalPlayTime = rows.getLong("totalPlayTime").coerceAtLeast(0L),
                            artistIds = listOfNotNull(artistId),
                            artists = listOfNotNull(artistName?.takeIf(String::isNotBlank)),
                        )
                    } else if (artistId != null && artistName != null && artistId !in existing.artistIds) {
                        songs[id] = existing.copy(
                            artistIds = existing.artistIds + artistId,
                            artists = existing.artists + artistName,
                        )
                    }
                }
            }
        }
        return songs.mapValuesTo(LinkedHashMap()) { (_, info) -> info.toSong() }
    }

    private fun eventInstant(value: Long): Instant? {
        if (value <= 0L) return null
        val millis = if (value >= 100_000_000_000L) value else value * 1_000L
        return runCatching { Instant.ofEpochMilli(millis) }.getOrNull()
    }

    private data class ArchiveSong(
        val id: String,
        val title: String,
        val albumId: String?,
        val albumName: String?,
        val artwork: String?,
        val totalPlayTime: Long,
        val artistIds: List<String>,
        val artists: List<String>,
    ) {
        fun toSong(): ArchiveSongInfo = ArchiveSongInfo(
            song = Song(
                videoId = id,
                title = title,
                artist = artists.joinToString(" & "),
                thumbnailUrl = artwork,
                artistId = artistIds.firstOrNull(),
                albumId = albumId,
                albumName = albumName,
            ),
            totalPlayTime = totalPlayTime,
        )
    }

    private data class ArchiveSongInfo(val song: Song, val totalPlayTime: Long)
}
