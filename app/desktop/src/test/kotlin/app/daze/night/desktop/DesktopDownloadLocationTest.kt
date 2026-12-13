package app.daze.night.desktop

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopDownloadLocationTest {
    @Test
    fun defaultsToPrivatePlatformDataDirectories() {
        val home = Path.of("test-home").toString()
        val appData = Path.of("test-app-data").toString()
        val xdgData = Path.of("test-xdg-data").toString()
        assertEquals(
            Path.of(appData, "Daze", "Downloads"),
            DesktopDownloadManager.downloadDirectory(false, "Windows 11", home, mapOf("LOCALAPPDATA" to appData)),
        )
        assertEquals(
            Path.of(home, "Library", "Application Support", "Daze", "Downloads"),
            DesktopDownloadManager.downloadDirectory(false, "Mac OS X", home, emptyMap()),
        )
        assertEquals(
            Path.of(xdgData, "daze", "downloads"),
            DesktopDownloadManager.downloadDirectory(false, "Linux", home, mapOf("XDG_DATA_HOME" to xdgData)),
        )
    }

    @Test
    fun exportUsesTheMusicDazeFolderOnEveryPlatform() {
        assertEquals(
            Path.of("test-home", "Music", "daze"),
            DesktopDownloadManager.downloadDirectory(true, "Windows 11", "test-home", emptyMap()),
        )
        assertEquals(
            Path.of("test-home", "Music", "daze"),
            DesktopDownloadManager.downloadDirectory(true, "Mac OS X", "test-home", emptyMap()),
        )
    }
}
