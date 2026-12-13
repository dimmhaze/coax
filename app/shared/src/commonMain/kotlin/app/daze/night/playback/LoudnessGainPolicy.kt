package app.daze.night.playback

import kotlin.math.pow
import kotlin.math.roundToInt

/** The gain range and conversion used by Android and Desktop's metadata-driven normalizer. */
object LoudnessGainPolicy {
    const val MIN_GAIN_MILLIBELS = -1500
    const val MAX_GAIN_MILLIBELS = 300

    fun gainMillibels(sourceLoudnessDb: Double?): Int? {
        if (sourceLoudnessDb == null || !sourceLoudnessDb.isFinite()) return null
        val requested = -sourceLoudnessDb * 100.0
        return when {
            requested <= MIN_GAIN_MILLIBELS -> MIN_GAIN_MILLIBELS
            requested >= MAX_GAIN_MILLIBELS -> MAX_GAIN_MILLIBELS
            else -> requested.roundToInt()
        }
    }

    fun gainDecibels(sourceLoudnessDb: Double?): Float? =
        gainMillibels(sourceLoudnessDb)?.div(100f)

    fun linearGain(sourceLoudnessDb: Double?): Float =
        gainMillibels(sourceLoudnessDb)?.let { 10.0.pow(it / 2000.0).toFloat() } ?: 1f
}
