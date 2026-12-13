package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
