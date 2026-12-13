package app.daze.night.playback.smart

/** Android and Desktop share the exact model files, size checks and release hashes. */
data class AutomixModelSpec(
    val fileName: String,
    val bytes: Long,
    val sha256: String,
)

object AutomixModelCatalog {
    const val RELEASE_TAG = "AIModels"
    const val RELEASE_BASE_URL = "https://github.com/stillrever/daze/releases/download/$RELEASE_TAG/model_"

    val BEAT = AutomixModelSpec(
        fileName = BeatTracker.MODEL_ASSET,
        bytes = 23_138_816,
        sha256 = "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
    )

    val VOCALS = AutomixModelSpec(
        fileName = VocalTracker.MODEL_ASSET,
        bytes = 9_054_206,
        sha256 = "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
    )

    val ALL = listOf(BEAT, VOCALS)
    val totalBytes: Long = ALL.sumOf(AutomixModelSpec::bytes)
}
