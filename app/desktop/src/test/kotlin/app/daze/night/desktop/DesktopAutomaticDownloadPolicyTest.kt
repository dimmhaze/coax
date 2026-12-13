package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAutomaticDownloadPolicyTest {
    private val song = Song(videoId = "abcdefghijk", title = "Track", artist = "Artist", thumbnailUrl = null)

    @Test
    fun queuesOnlyRemoteTracksThatAreNotSavedOrAlreadyActive() {
        assertTrue(shouldQueueAutomaticDownload(song, emptySet(), emptySet()))
        assertFalse(shouldQueueAutomaticDownload(song, setOf(song.videoId), emptySet()))
        assertFalse(shouldQueueAutomaticDownload(song, emptySet(), setOf(song.videoId)))
        assertFalse(shouldQueueAutomaticDownload(song.copy(videoId = ""), emptySet(), emptySet()))
        assertFalse(shouldQueueAutomaticDownload(song.copy(localPath = "C:/Music/track.flac"), emptySet(), emptySet()))
        assertFalse(shouldQueueAutomaticDownload(song.copy(localUri = "file:///Music/track.flac"), emptySet(), emptySet()))
    }

    @Test
    fun doesNotQueueUnresolvedSpotifyPlaceholders() {
        assertFalse(
            shouldQueueAutomaticDownload(
                song.copy(videoId = "sp:spotify:track:0123456789abcdef"),
                emptySet(),
                emptySet(),
            ),
        )
    }

    @Test
    fun asksBeforeLargeAutomaticBatchesLikeAndroid() {
        assertFalse(requiresAutomaticDownloadConfirmation(0))
        assertFalse(requiresAutomaticDownloadConfirmation(50))
        assertTrue(requiresAutomaticDownloadConfirmation(51))
    }

    @Test
    fun onlyRemotePlaylistIdsAreScheduledForSynchronization() {
        assertEquals("VLPL123", syncableDownloadedPlaylistId("PL123"))
        assertEquals("VLPL123", syncableDownloadedPlaylistId("VLPL123"))
        assertEquals(null, syncableDownloadedPlaylistId("desktop-playlist:123"))
        assertEquals(null, syncableDownloadedPlaylistId("MPRE123"))
    }
}
