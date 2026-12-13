package app.daze.night.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LoudnessGainPolicyTest {

    @Test
    fun sourceLevelIsClampedToAndroidsSupportedCorrectionRange() {
        assertEquals(-600, LoudnessGainPolicy.gainMillibels(6.0))
        assertEquals(-15f, LoudnessGainPolicy.gainDecibels(40.0))
        assertEquals(3f, LoudnessGainPolicy.gainDecibels(-20.0))
        assertEquals(-1500, LoudnessGainPolicy.gainMillibels(Double.MAX_VALUE))
        assertEquals(300, LoudnessGainPolicy.gainMillibels(-Double.MAX_VALUE))
    }

    @Test
    fun missingOrInvalidSourceLevelMeansUnityGain() {
        assertNull(LoudnessGainPolicy.gainMillibels(null))
        assertNull(LoudnessGainPolicy.gainMillibels(Double.NaN))
        assertNull(LoudnessGainPolicy.gainDecibels(Double.POSITIVE_INFINITY))
        assertEquals(1f, LoudnessGainPolicy.linearGain(null))
    }

    @Test
    fun decibelsConvertToLinearGain() {
        assertEquals(0.5012f, LoudnessGainPolicy.linearGain(6.0), 0.001f)
        assertEquals(1.4125f, LoudnessGainPolicy.linearGain(-20.0), 0.001f)
    }
}
