package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopDazeLinksTest {
    @Test
    fun buildsThePhonesShareLinks() {
        assertEquals("https://coax.site/open/song/dQw4w9WgXcQ", DesktopDazeLinks.song("dQw4w9WgXcQ"))
        assertEquals("https://coax.site/open/playlist/PL123", DesktopDazeLinks.browse("VLPL123"))
        assertEquals("https://coax.site/open/playlist/PL123", DesktopDazeLinks.browse("PL123", playlist = true))
        assertEquals("https://coax.site/open/album/MPREb_abc", DesktopDazeLinks.browse("MPREb_abc"))
        assertEquals("https://coax.site/open/artist/UCabcdefgh", DesktopDazeLinks.browse("UCabcdefgh"))
    }

    @Test
    fun readsAppAndWebLinks() {
        val song = DesktopDazeLinks.Target(DesktopDazeLinks.Kind.SONG, "dQw4w9WgXcQ")
        assertEquals(song, DesktopDazeLinks.parse("daze://open/song/dQw4w9WgXcQ"))
        assertEquals(song, DesktopDazeLinks.parse("https://coax.site/open/song/dQw4w9WgXcQ"))
        assertEquals(
            DesktopDazeLinks.Target(DesktopDazeLinks.Kind.PLAYLIST, "PL1"),
            DesktopDazeLinks.parse("daze://open/playlist/VLPL1"),
        )
    }

    @Test
    fun refusesAnythingElse() {
        assertNull(DesktopDazeLinks.parse("daze://open/song/short"))
        assertNull(DesktopDazeLinks.parse("https://evil.example/open/song/dQw4w9WgXcQ"))
        assertNull(DesktopDazeLinks.parse("https://coax.site:8443/open/song/dQw4w9WgXcQ"))
        assertNull(DesktopDazeLinks.parse("daze://open/album/notarelease"))
        assertNull(DesktopDazeLinks.parse("daze://open/song/dQw4w9WgXcQ/../x"))
        assertNull(DesktopDazeLinks.parse("show"))
    }
}
