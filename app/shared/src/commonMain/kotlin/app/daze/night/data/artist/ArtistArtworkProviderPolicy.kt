package app.daze.night.data.artist

import app.daze.night.data.settings.ProviderOrderPolicy

/** The Android artist-page order: verified Apple artist art first, YouTube Music fallback second. */
object ArtistArtworkProviderPolicy {
    const val APPLE = "apple"
    const val YOUTUBE = "youtube"

    val availableProviders = listOf(APPLE, YOUTUBE)
    val defaultOrder = listOf(APPLE, YOUTUBE)

    fun displayOrder(savedOrder: List<String>?): List<String> =
        ProviderOrderPolicy.normalize(savedOrder, availableProviders, defaultOrder)

    fun enabledOrder(savedOrder: List<String>?, disabledIds: Set<String>): List<String> =
        ProviderOrderPolicy.enabledInOrder(displayOrder(savedOrder), availableProviders.toSet() - disabledIds)
}
