package app.daze.night.desktop

import app.daze.night.data.listentogether.JamInvite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopListenTogetherTest {

    @Test
    fun `missing server config uses the shared Daze endpoint and preserves overrides`() {
        assertEquals("https://listen.coax.site", defaultListenTogetherServer(null))
        assertEquals("https://listen.coax.site", defaultListenTogetherServer("  "))
        assertEquals("https://party.example.com", defaultListenTogetherServer("https://party.example.com"))
    }

    @Test
    fun `server address is canonicalized before it is persisted`() {
        assertEquals(
            "https://party.example.com/base",
            DesktopListenTogether.normalizeServerUrl(" PARTY.Example.com/base/ ").getOrThrow(),
        )
        assertEquals("", DesktopListenTogether.normalizeServerUrl("  ").getOrThrow())
    }

    @Test
    fun `unsafe or ambiguous server addresses are rejected`() {
        listOf(
            "ftp://party.example.com",
            "https://user:pass@party.example.com",
            "https://party.example.com?secret=yes",
            "https://party.example.com/#fragment",
            "https://party.example.com/a/../b",
            "party example.com",
            "https://party.example.com:99999",
        ).forEach { address ->
            assertTrue(
                DesktopListenTogether.normalizeServerUrl(address).isFailure,
                "$address should not be accepted",
            )
        }
    }
}
