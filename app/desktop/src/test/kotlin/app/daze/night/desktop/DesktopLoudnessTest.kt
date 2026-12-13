package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopLoudnessTest {

    @Test
    fun desktopPolicyAttenuatesBoostsAndLeavesUnmeasuredSourcesAlone() {
        assertEquals(1f, DesktopLoudnessPolicy.gainFor(enabled = false, sourceLoudnessDb = 9.0))
        assertEquals(1f, DesktopLoudnessPolicy.gainFor(enabled = true, sourceLoudnessDb = null))
        assertEquals(0.5012f, DesktopLoudnessPolicy.gainFor(enabled = true, sourceLoudnessDb = 6.0), 0.001f)
        assertEquals(-6f, DesktopLoudnessPolicy.targetGainDb(enabled = true, sourceLoudnessDb = 6.0))
        assertNull(DesktopLoudnessPolicy.targetGainDb(enabled = false, sourceLoudnessDb = 6.0))
    }

    @Test
    fun perTrackProcessorAppliesGainAndSmoothlyFollowsLateMetadata() {
        var target = 1f
        val processor = DesktopTrackLoudness("track") { target }
        val rate = 44_100
        val channels = 2
        val first = sine(0.8f, frames = 2048, rate = rate, channels = channels)
        processor.process(first, first.size, rate, channels)
        assertEquals(0.8f, peak(first), 0.01f)

        target = 0.5f
        val easing = sine(0.8f, frames = 4096, rate = rate, channels = channels)
        processor.process(easing, easing.size, rate, channels)
        assertTrue(peak(easing, fromFrame = 0) > 0.7f)

        val settled = sine(0.8f, frames = 4096, rate = rate, channels = channels)
        processor.process(settled, settled.size, rate, channels)
        assertEquals(0.4f, peak(settled, fromFrame = 3000), 0.01f)
    }

    @Test
    fun boostedAudioIsLimitedBelowFullScale() {
        val processor = DesktopTrackLoudness("track") { 1.4f }
        val samples = sine(0.99f, frames = 4096, rate = 44_100, channels = 2)
        processor.process(samples, samples.size, sampleRate = 44_100, channels = 2)
        assertTrue(peak(samples) <= 0.986f)
    }

    @Test
    fun pipelineLabelsOnlyTheCorrectionItCanMeasure() {
        assertNull(DesktopAudioPipeline().resampling)
        assertEquals(
            false,
            DesktopAudioPipeline(decodedSampleRateHz = 44_100, outputSampleRateHz = 44_100).resampling,
        )
        assertEquals(
            true,
            DesktopAudioPipeline(decodedSampleRateHz = 44_100, outputSampleRateHz = 48_000).resampling,
        )
        assertEquals(
            "On · source loudness metadata unavailable",
            DesktopAudioPipeline(loudnessEnabled = true).loudnessStatus,
        )
        assertEquals(
            "On · target +2.5 dB",
            DesktopAudioPipeline(loudnessEnabled = true, loudnessTargetGainDb = 2.5f).loudnessStatus,
        )
        assertEquals("Off", DesktopAudioPipeline(loudnessEnabled = false).loudnessStatus)
    }

    @Test
    fun settingPersistsAndIsIncludedInDesktopBackups() {
        val previous = DesktopPlayerSettings.loudnessNormalization.value
        try {
            DesktopPlayerSettings.set(DesktopPlayerSettings.loudnessNormalization, !previous)
            assertEquals(!previous, DesktopPlayerSettings.loudnessNormalization.value)
            assertEquals(!previous, DesktopPersistence().boolean("loudness_normalization", previous))
            assertEquals(
                (!previous).toString(),
                DesktopDataTransfer.snapshot().settings["desktop.loudness_normalization"]?.value,
            )
        } finally {
            DesktopPlayerSettings.set(DesktopPlayerSettings.loudnessNormalization, previous)
        }
    }

    private fun sine(amplitude: Float, frames: Int, rate: Int, channels: Int): FloatArray =
        FloatArray(frames * channels) { index ->
            amplitude * kotlin.math.sin(2.0 * Math.PI * 440.0 * (index / channels) / rate).toFloat()
        }

    private fun peak(samples: FloatArray, fromFrame: Int = 0): Float =
        samples.drop(fromFrame * 2).maxOf { kotlin.math.abs(it) }
}
