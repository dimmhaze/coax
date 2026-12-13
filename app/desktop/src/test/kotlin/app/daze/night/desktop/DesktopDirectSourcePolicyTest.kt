package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopDirectSourcePolicyTest {

    @Test
    fun directSourceRequiresAnEnabledSettingAnAudioTrackAndAnAddonOutsideListenTogether() {
        assertFalse(DesktopDirectSourcePolicy.shouldTryDirectSource(false, false, false, 1))
        assertFalse(DesktopDirectSourcePolicy.shouldTryDirectSource(true, true, false, 1))
        assertFalse(DesktopDirectSourcePolicy.shouldTryDirectSource(true, false, true, 1))
        assertFalse(DesktopDirectSourcePolicy.shouldTryDirectSource(true, false, false, 0))
        assertTrue(DesktopDirectSourcePolicy.shouldTryDirectSource(true, false, false, 1))
    }

    @Test
    fun directSourceRequiresTheSameArtistAndARealRuntimeMatch() {
        val target = song("youtube-1", "Shayar", "Prabhakar Raj", "4:08")

        assertTrue(DesktopDirectSourcePolicy.isSameRecording(song("addon-1", "Shayar", "Prabhakar Raj", "4:13"), target))
        assertFalse(DesktopDirectSourcePolicy.isSameRecording(song("addon-2", "Shayar", "Another Artist", "4:08"), target))
        assertFalse(DesktopDirectSourcePolicy.isSameRecording(song("addon-3", "Shayar", "Prabhakar Raj", "4:14"), target))
        assertFalse(DesktopDirectSourcePolicy.isSameRecording(song("addon-4", "Shayar", "Prabhakar Raj", null), target))
    }

    @Test
    fun directSourceSettingPersistsAndIsIncludedInDesktopBackups() {
        val store = DesktopPersistence()
        val oldValue = store.boolean("direct_source_stream", false)
        try {
            DesktopPlayerSettings.set(DesktopPlayerSettings.directSourceStream, !oldValue)
            assertTrue(DesktopPersistence().boolean("direct_source_stream", false) != oldValue)
            assertNotNull(DesktopDataTransfer.snapshot().settings["desktop.direct_source_stream"])
        } finally {
            DesktopPlayerSettings.set(DesktopPlayerSettings.directSourceStream, oldValue)
        }
    }

    private fun song(id: String, title: String, artist: String, duration: String?) = Song(
        videoId = id,
        title = title,
        artist = artist,
        thumbnailUrl = "",
        durationText = duration,
    )
}
