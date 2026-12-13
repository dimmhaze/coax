package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopAtmosPlaybackTest {

    @Test
    fun deliveryReadoutDistinguishesStereoFallbackAndMultichannelDecode() {
        assertNull(DesktopAtmosPlayback.deliveryLabel(isAtmosSource = false, decodedChannels = 2, outputChannels = 2))
        assertEquals(
            "Stereo fallback · Atmos source decoded to 2-channel PCM; native Atmos passthrough is unavailable",
            DesktopAtmosPlayback.deliveryLabel(isAtmosSource = true, decodedChannels = 2, outputChannels = 2),
        )
        assertEquals(
            "Compatible multichannel PCM decode · 6 ch; native Atmos passthrough is not used",
            DesktopAtmosPlayback.deliveryLabel(isAtmosSource = true, decodedChannels = 6, outputChannels = 6),
        )
    }

    @Test
    fun preferencePersistsAndIsIncludedInDesktopBackups() {
        val previous = DesktopPlayerSettings.dolbyAtmos.value
        try {
            DesktopPlayerSettings.setDolbyAtmos(!previous)
            assertEquals(!previous, DesktopPlayerSettings.dolbyAtmos.value)
            assertEquals(!previous, DesktopPersistence().boolean("dolby_atmos", previous))
            assertEquals(
                (!previous).toString(),
                DesktopDataTransfer.snapshot().settings["desktop.dolby_atmos"]?.value,
            )
        } finally {
            DesktopPlayerSettings.setDolbyAtmos(previous)
        }
    }
}
