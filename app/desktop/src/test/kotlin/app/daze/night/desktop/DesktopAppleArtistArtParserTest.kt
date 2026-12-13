package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DesktopAppleArtistArtParserTest {
    @Test
    fun extractsVerifiedPageArtworkFieldsAndResizesImages() {
        val result = DesktopAppleArtistArtParser.parse(
            """
            <script id="serialized-server-data" type="application/json">{
              "data": {
                "artistLogo": {"dictionary": {"url": "https://cdn.example/logo/{w}x{h}bb.{f}", "width": 1200, "height": 300}},
                "artwork": {"dictionary": {"url": "https://cdn.example/hero/{w}x{h}bb.{f}", "width": 2400, "height": 1200, "bgColor": "101820", "textColor1": "F0F0F0"}},
                "videoArtwork": {"dictionary": {"motionArtistSquare1x1": {"dictionary": {"video": "https://cdn.example/artist.m3u8", "previewFrame": {"bgColor": "222222", "textColor1": "EEEEEE"}}}}},
                "keyColor": "ABCDEF"
              }
            }</script>
            """.trimIndent(),
        )

        assertNotNull(result)
        assertEquals("https://cdn.example/hero/1200x600bb.jpg", result.heroUrl)
        assertEquals("https://cdn.example/logo/1000x250bb.png", result.logoUrl)
        assertEquals(4f, result.logoAspect)
        assertEquals("https://cdn.example/artist.m3u8", result.videoUrl)
        assertEquals(0xFF222222.toInt(), result.background)
        assertEquals(0xFFEEEEEE.toInt(), result.accent)
        assertEquals(0xFFABCDEF.toInt(), result.keyColor)
    }

    @Test
    fun rejectsHttpArtworkAndMotionUrls() {
        val result = DesktopAppleArtistArtParser.parse(
            """
            <script id="serialized-server-data">{
              "artistLogo": {"dictionary": {"url": "http://cdn.example/logo/{w}x{h}bb.{f}", "width": 100, "height": 100}},
              "artwork": {"dictionary": {"url": "https://cdn.example/hero/{w}x{h}bb.{f}", "width": 100, "height": 100}},
              "videoArtwork": {"dictionary": {"motionArtistSquare1x1": {"dictionary": {"video": "http://cdn.example/artist.m3u8"}}}}
            }</script>
            """.trimIndent(),
        )

        assertNotNull(result)
        assertNull(result.logoUrl)
        assertNull(result.videoUrl)
    }

    @Test
    fun rejectsMissingSerializedArtistArt() {
        assertNull(DesktopAppleArtistArtParser.parse("<script id=\"serialized-server-data\">{}</script>"))
    }
}
