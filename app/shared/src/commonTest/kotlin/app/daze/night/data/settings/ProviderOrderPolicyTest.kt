package app.daze.night.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ProviderOrderPolicyTest {
    private val available = listOf("spotify", "apple", "tidal", "community")
    private val defaults = listOf("spotify", "apple", "tidal", "community")

    @Test
    fun `saved order drops unknown and duplicate identifiers and appends newly available providers`() {
        assertEquals(
            listOf("tidal", "spotify", "apple", "community", "lyrics"),
            ProviderOrderPolicy.normalize(
                savedOrder = listOf("tidal", "retired", "tidal", "spotify"),
                availableIds = available + "lyrics",
                defaultOrder = defaults + "lyrics",
            ),
        )
    }

    @Test
    fun `missing saved order uses declared defaults`() {
        assertEquals(defaults, ProviderOrderPolicy.normalize(null, available, defaults))
    }

    @Test
    fun `moving a provider preserves all other relative order`() {
        assertEquals(
            listOf("tidal", "spotify", "apple", "community"),
            ProviderOrderPolicy.move(defaults, fromIndex = 2, toIndex = 0),
        )
    }

    @Test
    fun `invalid move leaves the provided order untouched`() {
        assertSame(defaults, ProviderOrderPolicy.move(defaults, fromIndex = -1, toIndex = 0))
        assertSame(defaults, ProviderOrderPolicy.move(defaults, fromIndex = 0, toIndex = 9))
    }

    @Test
    fun `disabled providers are removed without changing enabled order`() {
        assertEquals(
            listOf("spotify", "tidal"),
            ProviderOrderPolicy.enabledInOrder(defaults, setOf("tidal", "spotify")),
        )
    }

    @Test
    fun `first override is temporary and does not mutate saved order`() {
        val saved = listOf("apple", "tidal", "community", "spotify")
        assertEquals(
            listOf("spotify", "apple", "tidal", "community"),
            ProviderOrderPolicy.withFirstOverride(saved, "spotify", saved.toSet()),
        )
        assertEquals(listOf("apple", "tidal", "community", "spotify"), saved)
    }

    @Test
    fun `a disabled preferred provider cannot be reintroduced by override`() {
        assertEquals(
            listOf("apple", "tidal", "community"),
            ProviderOrderPolicy.withFirstOverride(
                listOf("apple", "tidal", "community", "spotify"),
                "spotify",
                setOf("apple", "tidal", "community"),
            ),
        )
    }
}
