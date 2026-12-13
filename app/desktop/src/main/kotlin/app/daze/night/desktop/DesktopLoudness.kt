package app.daze.night.desktop

import app.daze.night.data.innertube.StreamResolver
import app.daze.night.playback.LoudnessGainPolicy
import app.daze.night.playback.LoudnessProcessor

/** Desktop cannot reliably identify built-in speakers, so the preference applies to every selected output. */
internal object DesktopLoudnessPolicy {
    fun targetGainDb(enabled: Boolean, sourceLoudnessDb: Double?): Float? =
        if (enabled) LoudnessGainPolicy.gainDecibels(sourceLoudnessDb) else null

    fun gainFor(enabled: Boolean, sourceLoudnessDb: Double?): Float =
        if (enabled) LoudnessGainPolicy.linearGain(sourceLoudnessDb) else 1f

    fun currentTargetGainDb(mediaId: String?): Float? {
        if (!DesktopPlayerSettings.loudnessNormalization.value) return null
        return mediaId?.let(StreamResolver::loudnessDbFor)
            ?.let(LoudnessGainPolicy::gainDecibels)
    }

    fun currentGainFor(mediaId: String): Float = gainFor(
        enabled = DesktopPlayerSettings.loudnessNormalization.value,
        sourceLoudnessDb = StreamResolver.loudnessDbFor(mediaId),
    )
}

/** A per-deck instance keeps gains independent while Desktop crossfades two decoded tracks. */
internal class DesktopTrackLoudness(
    mediaId: String,
    gainFor: (String) -> Float,
) {
    private val processor = LoudnessProcessor().apply {
        this.gainFor = gainFor
        track(mediaId, null)
    }

    fun process(samples: FloatArray, sampleCount: Int, sampleRate: Int, channels: Int) {
        processor.configureIfNeeded(sampleRate, channels)
        processor.process(samples, sampleCount / channels.coerceAtLeast(1))
    }
}
