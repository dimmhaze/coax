package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DesktopAudioOutputPathTest {

    @Test
    fun reportsOnlyTheBackendThatOpened() {
        assertNull(DesktopAudioOutputPath.forRoute(isOpen = false, usesWindowsWasapi = false))

        val wasapi = DesktopAudioOutputPath.forRoute(isOpen = true, usesWindowsWasapi = true)
        assertEquals("WASAPI", wasapi?.api)
        assertEquals("Shared · Windows audio engine may resample", wasapi?.mode)
        assertFalse(wasapi?.bitPerfectSupported ?: true)

        val javaSound = DesktopAudioOutputPath.forRoute(isOpen = true, usesWindowsWasapi = false)
        assertEquals("Java Sound", javaSound?.api)
        assertEquals("System mixer managed · exclusive mode unavailable", javaSound?.mode)
        assertFalse(javaSound?.bitPerfectSupported ?: true)
    }

    @Test
    fun pipelineCarriesTheLiveOutputPath() {
        val path = DesktopAudioOutputPath.forRoute(isOpen = true, usesWindowsWasapi = true)
        assertEquals(path, DesktopAudioPipeline(outputPath = path).outputPath)
    }
}
