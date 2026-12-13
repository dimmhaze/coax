package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopPreferUsbDacTest {

    private val devices = listOf(
        DesktopAudioDevice("builtin", "Built-in speakers", "Internal output"),
        DesktopAudioDevice("usb-dac", "USB Audio DAC", "USB audio endpoint"),
    )

    @Test
    fun preferenceUsesUsbAudioOnlyForTheSystemDefaultChoice() {
        assertEquals(
            DesktopAudioDevices.SYSTEM_DEFAULT,
            DesktopAudioDevicePolicy.playbackSelection(
                selected = DesktopAudioDevices.SYSTEM_DEFAULT,
                preferUsbDac = false,
                devices = devices,
            ),
        )
        assertEquals(
            "usb-dac",
            DesktopAudioDevicePolicy.playbackSelection(
                selected = DesktopAudioDevices.SYSTEM_DEFAULT,
                preferUsbDac = true,
                devices = devices,
            ),
        )
        assertEquals(
            "builtin",
            DesktopAudioDevicePolicy.playbackSelection(
                selected = "builtin",
                preferUsbDac = true,
                devices = devices,
            ),
        )
    }

    @Test
    fun preferenceFallsBackWhenNoUsbAudioDeviceIsPresent() {
        assertEquals(
            DesktopAudioDevices.SYSTEM_DEFAULT,
            DesktopAudioDevicePolicy.playbackSelection(
                selected = DesktopAudioDevices.SYSTEM_DEFAULT,
                preferUsbDac = true,
                devices = listOf(devices.first()),
            ),
        )
        assertTrue(DesktopAudioDevicePolicy.isUsbAudioDevice(devices[1]))
    }

    @Test
    fun preferencePersistsAndIsIncludedInDesktopBackups() {
        val previous = DesktopPlayerSettings.preferUsbDac.value
        try {
            DesktopPlayerSettings.set(DesktopPlayerSettings.preferUsbDac, !previous)
            assertEquals(!previous, DesktopPersistence().boolean("prefer_usb_dac", previous))
            assertNotNull(DesktopDataTransfer.snapshot().settings["desktop.prefer_usb_dac"])
        } finally {
            DesktopPlayerSettings.set(DesktopPlayerSettings.preferUsbDac, previous)
        }
    }
}
