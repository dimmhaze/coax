package app.daze.night.data.canvas

import app.daze.night.data.settings.ProviderOrderPolicy

/** The shared provider identifiers and defaults used by Android Mobile, TV and Desktop. */
object CanvasProviderPolicy {
    const val SPOTIFY = "spotify"
    const val APPLE = "apple"
    const val TIDAL = "tidal"
    const val COMMUNITY = "community"

    val availableProviders = listOf(SPOTIFY, APPLE, TIDAL, COMMUNITY)
    val spotifyPreferredDefault = listOf(SPOTIFY, APPLE, TIDAL, COMMUNITY)
    val catalogueFirstDefault = listOf(APPLE, TIDAL, COMMUNITY, SPOTIFY)

    /** Order shown before resolution; disabled providers remain visible and a custom order is intact. */
    fun displayOrder(savedOrder: List<String>?, preferSpotify: Boolean): List<String> =
        ProviderOrderPolicy.normalize(
            savedOrder = savedOrder,
            availableIds = availableProviders,
            defaultOrder = if (preferSpotify) spotifyPreferredDefault else catalogueFirstDefault,
        )

    /**
     * Returns the effective order. `savedOrder == null` means the user has not customized the
     * order, so the Android default changes with the Spotify preference. A saved order remains
     * intact when Spotify is temporarily promoted.
     */
    fun resolve(
        savedOrder: List<String>?,
        preferSpotify: Boolean,
        enabledProviderIds: Set<String> = availableProviders.toSet(),
        availableIds: List<String> = availableProviders,
    ): List<String> {
        val defaults = if (preferSpotify) spotifyPreferredDefault else catalogueFirstDefault
        val normalized = ProviderOrderPolicy.normalize(savedOrder, availableIds, defaults)
        val enabled = ProviderOrderPolicy.enabledInOrder(normalized, enabledProviderIds)
        return if (preferSpotify) {
            ProviderOrderPolicy.withFirstOverride(enabled, SPOTIFY, enabledProviderIds)
        } else {
            enabled
        }
    }
}
