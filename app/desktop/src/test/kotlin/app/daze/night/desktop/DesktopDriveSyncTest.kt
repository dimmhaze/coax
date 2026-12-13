package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DesktopDriveSyncTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun bucketMathAddsAndSubtractsWithoutLosingLocalListening() {
        val local = DesktopListeningStats.Bucket("2026-12")
        local.tracks["shared"] = DesktopReplayEntry(Song("shared", "Song", "Artist", null), 90_000L, 2)
        local.tracks["local-only"] = DesktopReplayEntry(Song("local-only", "Local", "Artist", null), 30_000L, 1)
        local.hours[8] = 120_000L
        local.days["2026-12-13"] = 120_000L

        val synced = DesktopListeningStats.Bucket("2026-12")
        synced.tracks["shared"] = DesktopReplayEntry(Song("shared", "Song", "Artist", null), 20_000L, 1)
        synced.tracks["remote-only"] = DesktopReplayEntry(Song("remote-only", "Remote", "Artist", null), 15_000L, 1)
        synced.hours[8] = 25_000L
        synced.days["2026-12-13"] = 25_000L

        val combined = DesktopBucketMath.plus(local, synced)
        assertEquals(110_000L, combined.tracks.getValue("shared").listenedMs)
        assertEquals(3, combined.tracks.getValue("shared").plays)
        assertEquals(15_000L, combined.tracks.getValue("remote-only").listenedMs)
        assertEquals(145_000L, combined.hours[8])
        assertEquals(145_000L, combined.days.getValue("2026-12-13"))

        val localAgain = DesktopBucketMath.minus(combined, synced)
        assertEquals(90_000L, localAgain.tracks.getValue("shared").listenedMs)
        assertEquals(2, localAgain.tracks.getValue("shared").plays)
        assertEquals(30_000L, localAgain.tracks.getValue("local-only").listenedMs)
        assertFalse("remote-only" in localAgain.tracks)
        assertEquals(120_000L, localAgain.hours[8])
        assertEquals(120_000L, localAgain.days.getValue("2026-12-13"))
    }

    @Test
    fun driveManifestRoundTripsAndReadsPhoneManifestWithoutDesktopSettings() {
        val manifest = DesktopDeviceManifest(
            deviceId = "desktop-device",
            name = "This computer",
            ownerInstall = "install-id",
            updatedAt = 1_765_000_000_000L,
            versionName = "2.0",
            months = mapOf("2026-12" to "month-hash"),
            desktopSettings = mapOf("theme" to DesktopDataTransfer.PrefValue("string", "dark")),
        )
        val encoded = json.encodeToString(DesktopDeviceManifest.serializer(), manifest)
        assertEquals(manifest, json.decodeFromString(DesktopDeviceManifest.serializer(), encoded))

        val phoneManifest = """
            {"schema":1,"deviceId":"phone-device","name":"Phone","ownerInstall":"phone-install",
             "updatedAt":1765000000000,"versionName":"2.0","months":{"2026-12":"phone-hash"},
             "settings":{"theme":{"type":"string","value":"dark"}}}
        """.trimIndent()
        val phoneDecoded = json.decodeFromString(DesktopDeviceManifest.serializer(), phoneManifest)
        assertEquals("phone-device", phoneDecoded.deviceId)
        assertEquals("dark", phoneDecoded.settings.getValue("theme").value)
        assertEquals(emptyMap(), phoneDecoded.desktopSettings)
    }
}
