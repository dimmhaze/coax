package app.daze.night.data.canvas

import kotlin.test.Test
import kotlin.test.assertEquals

class CanvasProviderPolicyTest {
    @Test
    fun displayOrderFollowsAndroidDefaultUntilCustomized() {
        assertEquals(
            CanvasProviderPolicy.spotifyPreferredDefault,
            CanvasProviderPolicy.displayOrder(savedOrder = null, preferSpotify = true),
        )
        assertEquals(
            CanvasProviderPolicy.catalogueFirstDefault,
            CanvasProviderPolicy.displayOrder(savedOrder = null, preferSpotify = false),
        )
        val custom = listOf("tidal", "spotify", "community", "apple")
        assertEquals(custom, CanvasProviderPolicy.displayOrder(savedOrder = custom, preferSpotify = false))
    }

    @Test
    fun `unmodified preference uses Spotify first by default`() {
        assertEquals(
            listOf("spotify", "apple", "tidal", "community"),
            CanvasProviderPolicy.resolve(savedOrder = null, preferSpotify = true),
        )
    }

    @Test
    fun `turning off Spotify preference uses the catalogue first Android default`() {
        assertEquals(
            listOf("apple", "tidal", "community", "spotify"),
            CanvasProviderPolicy.resolve(savedOrder = null, preferSpotify = false),
        )
    }

    @Test
    fun `custom order remains authoritative when Spotify preference is off`() {
        val custom = listOf("tidal", "community", "spotify", "apple")
        assertEquals(custom, CanvasProviderPolicy.resolve(savedOrder = custom, preferSpotify = false))
    }

    @Test
    fun `Spotify preference temporarily promotes Spotify while preserving custom order`() {
        val custom = listOf("tidal", "community", "spotify", "apple")
        assertEquals(
            listOf("spotify", "tidal", "community", "apple"),
            CanvasProviderPolicy.resolve(savedOrder = custom, preferSpotify = true),
        )
        assertEquals(listOf("tidal", "community", "spotify", "apple"), custom)
    }

    @Test
    fun `disabled Spotify is excluded even when it is the preferred provider`() {
        assertEquals(
            listOf("apple", "tidal", "community"),
            CanvasProviderPolicy.resolve(
                savedOrder = null,
                preferSpotify = true,
                enabledProviderIds = setOf("apple", "tidal", "community"),
            ),
        )
    }
}
