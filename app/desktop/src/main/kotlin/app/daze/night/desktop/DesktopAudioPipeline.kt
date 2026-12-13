package app.daze.night.desktop

/**
 * The playback signal chain as it stands right now — what the engine can say about each stage
 * between the stream arriving and the samples reaching the device.
 *
 * Every field is nullable because the chain is only partly built until something is playing.
 */
internal data class DesktopAudioPipeline(
    /** What the engine is actually playing, which the screen's own copy can lag behind. */
    val sourceFormat: DesktopStreamFormat? = null,
    /** The channels present in the source before decoding, when measured. */
    val sourceChannels: Int? = null,
    /** Whether the selected source explicitly declared an Atmos mix. */
    val sourceIsDolbyAtmos: Boolean = false,
    val decoderName: String? = null,
    val decodedSampleRateHz: Int? = null,
    val decodedChannels: Int? = null,
    val outputSampleRateHz: Int? = null,
    val outputChannels: Int? = null,
    val outputIsFloat: Boolean? = null,
    val outputBytesPerSample: Int? = null,
    val outputPath: DesktopAudioOutputPath? = null,
    val deviceName: String? = null,
    val bufferBytes: Int = 0,
    val equalizerEnabled: Boolean = false,
    val loudnessEnabled: Boolean? = null,
    val loudnessTargetGainDb: Float? = null,
    val skipSilence: Boolean = false,
) {
    /** Desktop output is decoded PCM; it is not native Atmos bitstream passthrough. */
    val atmosDelivery: String?
        get() = DesktopAtmosPlayback.deliveryLabel(sourceIsDolbyAtmos, decodedChannels, outputChannels)

    /** The decoder under its usual name, the same one the quality badge shows. */
    val decoderLabel: String?
        get() = decoderName?.let { DesktopStreamFormat(codec = it).codecLabel }

    /** Whether the decoder's rate had to be converted to reach the device. */
    val resampling: Boolean?
        get() = if (decodedSampleRateHz == null || outputSampleRateHz == null) {
            null
        } else {
            decodedSampleRateHz != outputSampleRateHz
        }

    val loudnessStatus: String?
        get() = when {
            loudnessEnabled == null -> null
            !loudnessEnabled -> "Off"
            loudnessTargetGainDb == null -> "On · source loudness metadata unavailable"
            else -> "On · target ${"%+.1f".format(java.util.Locale.ROOT, loudnessTargetGainDb)} dB"
        }
}

/** The route Daze opened; hardware endpoint formats are not exposed by this playback stack. */
internal data class DesktopAudioOutputPath(
    val api: String,
    val mode: String,
    val bitPerfectSupported: Boolean,
) {
    companion object {
        fun forRoute(isOpen: Boolean, usesWindowsWasapi: Boolean): DesktopAudioOutputPath? {
            if (!isOpen) return null
            return if (usesWindowsWasapi) {
                DesktopAudioOutputPath(
                    api = "WASAPI",
                    mode = "Shared · Windows audio engine may resample",
                    bitPerfectSupported = false,
                )
            } else {
                DesktopAudioOutputPath(
                    api = "Java Sound",
                    mode = "System mixer managed · exclusive mode unavailable",
                    bitPerfectSupported = false,
                )
            }
        }
    }
}

internal object DesktopAtmosPlayback {
    fun deliveryLabel(isAtmosSource: Boolean, decodedChannels: Int?, outputChannels: Int?): String? {
        if (!isAtmosSource) return null
        if (decodedChannels == null || outputChannels == null) {
            return "Atmos source · output path not measured yet"
        }
        return if (decodedChannels > 2 && outputChannels > 2) {
            "Compatible multichannel PCM decode · $outputChannels ch; native Atmos passthrough is not used"
        } else {
            "Stereo fallback · Atmos source decoded to 2-channel PCM; native Atmos passthrough is unavailable"
        }
    }
}
