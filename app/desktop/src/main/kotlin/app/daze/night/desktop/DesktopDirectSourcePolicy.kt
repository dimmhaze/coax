package app.daze.night.desktop

import app.daze.night.data.model.Song
import app.daze.night.data.sources.TrackMatcher

/** The direct-source switch applies to matched audio, and is suspended for synchronized playback. */
internal object DesktopDirectSourcePolicy {
    const val LOOKUP_TIMEOUT_MS = 15_000L
    private const val MATCH_DURATION_DRIFT_SECONDS = 5

    fun shouldTryDirectSource(
        enabled: Boolean,
        inListenTogether: Boolean,
        isVideo: Boolean,
        enabledAddonCount: Int,
    ): Boolean = enabled && !inListenTogether && !isVideo && enabledAddonCount > 0

    /** Direct substitution is deliberately stricter than the ordinary catalogue fallback. */
    fun isSameRecording(candidate: Song, target: Song): Boolean =
        TrackMatcher.sharesArtist(target.artist, candidate.artist) &&
            DesktopTrackMatcher.withinSeconds(candidate, target, MATCH_DURATION_DRIFT_SECONDS)
}
