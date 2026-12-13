package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopDownloadPersistenceTest {
    @Test
    fun downloadSettingsSurviveReopeningThePersistenceStore() {
        val store = DesktopPersistence()
        val oldExport = store.boolean("export_downloads", false)
        val oldSync = store.boolean("sync_downloaded_playlists", true)
        val oldLiked = store.boolean("download_liked_songs", false)
        try {
            DesktopPlayerSettings.set(DesktopPlayerSettings.exportDownloads, !oldExport)
            DesktopPlayerSettings.set(DesktopPlayerSettings.syncDownloadedPlaylists, !oldSync)
            DesktopPlayerSettings.set(DesktopPlayerSettings.downloadLikedSongs, !oldLiked)
            val reopened = DesktopPersistence()
            assertEquals(!oldExport, reopened.boolean("export_downloads", false))
            assertEquals(!oldSync, reopened.boolean("sync_downloaded_playlists", true))
            assertEquals(!oldLiked, reopened.boolean("download_liked_songs", false))
            val backupSettings = DesktopDataTransfer.snapshot().settings
            assertNotNull(backupSettings["desktop.export_downloads"])
            assertNotNull(backupSettings["desktop.sync_downloaded_playlists"])
            assertNotNull(backupSettings["desktop.download_liked_songs"])
        } finally {
            DesktopPlayerSettings.set(DesktopPlayerSettings.exportDownloads, oldExport)
            DesktopPlayerSettings.set(DesktopPlayerSettings.syncDownloadedPlaylists, oldSync)
            DesktopPlayerSettings.set(DesktopPlayerSettings.downloadLikedSongs, oldLiked)
        }
    }

    @Test
    fun downloadedPlaylistRegistrySurvivesReopeningTheStore() {
        val store = DesktopPersistence()
        val old = store.downloadedPlaylistIds()
        val ids = setOf("VLPLtestplaylist", "VLLM")
        try {
            store.saveDownloadedPlaylistIds(ids)
            assertEquals(ids, DesktopPersistence().downloadedPlaylistIds())
            assertTrue(
                DesktopDataTransfer.snapshot().settings.keys.any { it.startsWith("desktop.downloaded_playlists.") },
            )
        } finally {
            store.saveDownloadedPlaylistIds(old)
        }
    }
}
