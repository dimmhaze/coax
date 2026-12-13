package app.daze.night.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NerdStatsAtmosTest {

    @Test
    fun onlyExplicitAtmosJocFormatsAreReportedAsAtmos() {
        assertTrue(NerdStats.isDolbyAtmosMime("audio/eac3-joc"))
        assertTrue(NerdStats.isDolbyAtmosMime("audio/ec-3-joc"))
        assertTrue(NerdStats.isDolbyAtmosMime("audio/dolby-atmos"))
        assertTrue(NerdStats.isDolbyAtmosMime("audio/EAC3-JOC; codecs=ec-3"))

        assertFalse(NerdStats.isDolbyAtmosMime("audio/eac3"))
        assertFalse(NerdStats.isDolbyAtmosMime("audio/ec-3"))
        assertFalse(NerdStats.isDolbyAtmosMime("audio/aac"))
        assertFalse(NerdStats.isDolbyAtmosMime(null))
    }
}
