package app.daze.night.data.canvas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArtistSignatureParseTest {

    @Test
    fun picksTheBestSignatureAcrossShapes() {
        val body = """
            { "signatures": [
              { "url": "https://x.test/a.png", "width": 100, "height": 100, "verification": "unverified" },
              { "asset": { "url": "https://x.test/b.svg", "format": "SVG", "width": 300, "height": 100 },
                "license": { "status": "known" }, "verification": "verified" },
              { "asset": "https://x.test/c.png" }
            ] }
        """.trimIndent()
        val best = ArtistSignatureRepository.parse(body)!!
        assertEquals("https://x.test/b.svg", best.imageUrl)
        assertEquals("svg", best.format)
        assertEquals(3f, best.aspect)
    }

    @Test
    fun ambiguousOrBrokenAnswersParseAsNothing() {
        assertNull(ArtistSignatureRepository.parse("""{ "matches": [ { "name": "A" } ] }"""))
        assertNull(ArtistSignatureRepository.parse("not json"))
    }
}
