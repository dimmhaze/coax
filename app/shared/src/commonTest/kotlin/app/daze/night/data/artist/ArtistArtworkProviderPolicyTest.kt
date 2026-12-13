package app.daze.night.data.artist

import kotlin.test.Test
import kotlin.test.assertEquals

class ArtistArtworkProviderPolicyTest {
    @Test
    fun keepsTheVerifiedAppleFirstAndroidDefault() {
        assertEquals(listOf("apple", "youtube"), ArtistArtworkProviderPolicy.displayOrder(null))
    }

    @Test
    fun customOrderAndDisabledSourcesAreAppliedWithoutLosingProviders() {
        assertEquals(
            listOf("youtube", "apple"),
            ArtistArtworkProviderPolicy.displayOrder(listOf("youtube", "unknown", "youtube")),
        )
        assertEquals(
            listOf("youtube"),
            ArtistArtworkProviderPolicy.enabledOrder(listOf("apple", "youtube"), setOf("apple")),
        )
    }
}
