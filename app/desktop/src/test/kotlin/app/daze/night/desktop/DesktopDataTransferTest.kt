package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.sql.DriverManager
import java.time.Instant
import java.time.ZoneId
import java.time.YearMonth
import java.util.Comparator
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopDataTransferTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun readsThePhonesBackupLayout() {
        // Trimmed from a phone export: extra fields (trackDays, days on entries) are ignored.
        val phone = """{"app":"daze","version":1,"versionName":"2.0","settings":{"theme":{"type":"string","value":"dark"}},
            "listening":[{"version":1,"month":"2026-11","tracks":[{"id":"abc","title":"Song","artist":"Band, Guest",
            "ms":60000,"plays":2,"days":{"2026-11-03":{"ms":60000,"plays":2}}}],"hours":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,60000],
            "days":{"3":60000},"trackDays":{}}]}"""
        val file = json.decodeFromString(DesktopDataTransfer.BackupFile.serializer(), phone)
        val bucket = DesktopDataTransfer.fromStored(file.listening.single())!!
        assertEquals(60_000L, bucket.tracks.getValue("abc").listenedMs)
        assertEquals(60_000L, bucket.days.getValue("2026-11-03"))
        assertEquals(60_000L, bucket.hours[23])
    }

    @Test
    fun roundTripsAMonth() {
        val bucket = DesktopListeningStats.Bucket("2026-12")
        bucket.tracks["x"] = DesktopReplayEntry(Song("x", "T", "A & B", null, albumName = "Al"), 5_000L, 1)
        bucket.days["2026-12-13"] = 5_000L
        val stored = DesktopDataTransfer.toStored(bucket)
        assertEquals(13, stored.days.keys.single())
        assertEquals("A", stored.artists.single().name)
        val back = DesktopDataTransfer.fromStored(stored)!!
        assertEquals(5_000L, back.days.getValue("2026-12-13"))
        assertEquals("Al", back.tracks.getValue("x").song.albumName)
    }

    @Test
    fun acceptsCompatibleBackupTagsWithTheSharedListeningFormat() {
        assertTrue(DesktopDataTransfer.supportsBackupApp("daze"))
        assertTrue(DesktopDataTransfer.supportsBackupApp("aveu"))
        assertTrue(DesktopDataTransfer.supportsBackupApp("BitChord"))
        assertTrue(DesktopDataTransfer.supportsBackupApp("NUVX"))
        assertTrue(DesktopDataTransfer.supportsBackupApp("Convx"))
        assertTrue(DesktopDataTransfer.supportsBackupApp("Metrolist"))
        assertFalse(DesktopDataTransfer.supportsBackupApp("another-app"))
    }

    @Test
    fun importsConvxZipDatabaseWithoutDoubleCountingItsEvents() {
        val directory = Files.createTempDirectory("daze-convx-test")
        try {
            val database = directory.resolve("song.db")
            DriverManager.getConnection("jdbc:sqlite:${database.toAbsolutePath()}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("CREATE TABLE song(id TEXT, title TEXT, albumId TEXT, albumName TEXT, thumbnailUrl TEXT, totalPlayTime INTEGER)")
                    statement.execute("CREATE TABLE artist(id TEXT, name TEXT)")
                    statement.execute("CREATE TABLE song_artist_map(songId TEXT, artistId TEXT, position INTEGER)")
                    statement.execute("CREATE TABLE event(id INTEGER, songId TEXT, timestamp INTEGER, playTime INTEGER)")
                    statement.execute("INSERT INTO song VALUES ('abc', 'Song', 'album', 'Album', 'art', 60000)")
                    statement.execute("INSERT INTO artist VALUES ('artist', 'Band')")
                    statement.execute("INSERT INTO song_artist_map VALUES ('abc', 'artist', 0)")
                    val timestamp = Instant.parse("2026-11-03T23:00:00Z").toEpochMilli()
                    statement.execute("INSERT INTO event VALUES (1, 'abc', $timestamp, 10000)")
                }
            }
            val archive = directory.resolve("convx.backup")
            ZipOutputStream(Files.newOutputStream(archive)).use { zip ->
                zip.putNextEntry(ZipEntry("song.db"))
                Files.copy(database, zip)
                zip.closeEntry()
            }

            val buckets = DesktopArchiveBackupImporter.read(archive.toFile()).associateBy { it.month }
            val eventMonth = YearMonth.from(Instant.parse("2026-11-03T23:00:00Z").atZone(ZoneId.systemDefault())).toString()
            assertEquals(10_000L, buckets.getValue(eventMonth).tracks.getValue("abc").listenedMs)
            assertEquals(1, buckets.getValue(eventMonth).tracks.getValue("abc").plays)
            assertEquals("Band", buckets.getValue(eventMonth).tracks.getValue("abc").song.artist)
            assertEquals(50_000L, buckets.getValue(DesktopListeningStats.LEGACY_MONTH).tracks.getValue("abc").listenedMs)
        } finally {
            Files.walk(directory).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }
    }

    @Test
    fun importsMetrolistZipHistoryWithoutImportingItsSettings() {
        val directory = Files.createTempDirectory("daze-metrolist-test")
        try {
            val database = directory.resolve("song.db")
            DriverManager.getConnection("jdbc:sqlite:${database.toAbsolutePath()}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("CREATE TABLE song(id TEXT, title TEXT, duration INTEGER, albumId TEXT, albumName TEXT, thumbnailUrl TEXT, totalPlayTime INTEGER)")
                    statement.execute("CREATE TABLE artist(id TEXT, name TEXT)")
                    statement.execute("CREATE TABLE song_artist_map(songId TEXT, artistId TEXT, position INTEGER)")
                    statement.execute("CREATE TABLE event(songId TEXT, timestamp INTEGER, playTime INTEGER)")
                    statement.execute("CREATE TABLE playCount(song TEXT, year INTEGER, month INTEGER, count INTEGER)")
                    statement.execute("INSERT INTO song VALUES ('abc', 'Song', 180000, 'album', 'Album', 'art', 75000)")
                    statement.execute("INSERT INTO artist VALUES ('artist', 'Band')")
                    statement.execute("INSERT INTO song_artist_map VALUES ('abc', 'artist', 0)")
                }
            }
            val archive = directory.resolve("metrolist.zip")
            ZipOutputStream(Files.newOutputStream(archive)).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write("{\"platform\":\"android\",\"databaseVersion\":1}".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("settings.json"))
                zip.write("{\"entries\":[]}".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("song.db"))
                Files.copy(database, zip)
                zip.closeEntry()
            }

            val backup = DesktopDataTransfer.readBackup(archive.toFile())
            assertEquals("metrolist", backup.app)
            assertTrue(backup.settings.isEmpty())
            val legacy = DesktopDataTransfer.fromStored(backup.listening.single())!!
            assertEquals(75_000L, legacy.tracks.getValue("abc").listenedMs)
            assertEquals(0, legacy.tracks.getValue("abc").plays)
            assertEquals("Band", legacy.tracks.getValue("abc").song.artist)
        } finally {
            Files.walk(directory).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }
    }
}
