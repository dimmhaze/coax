package app.daze.night.data.canvas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommunityCanvasIndexTest {
    @Test
    fun parsesTheDazeIndexContractAndKeepsTrackIdentity() {
        val parsed = CommunityCanvasIndex.parse(
            """{"kesariya|arijit singh":"4aW8mK6wE0Y","ignored":"short"}""",
        )

        assertEquals(
            listOf(CommunityCanvasIndex.Item("kesariya", "arijit singh", "4aW8mK6wE0Y")),
            parsed,
        )
        assertEquals(
            "https://canvas.coax.site/4aW8mK6wE0Y.mp4",
            CommunityCanvasIndex.mediaUrl("4aW8mK6wE0Y"),
        )
    }

    @Test
    fun rejectsMalformedIndexesAndUnsafeMediaIds() {
        assertNull(CommunityCanvasIndex.parse("not json"))
        assertEquals(emptyList(), CommunityCanvasIndex.parse("""{"Kesariya|Arijit":"https://evil.invalid/a.mp4"}"""))
        assertNull(CommunityCanvasIndex.mediaUrl("../../other"))
        assertTrue(CommunityCanvasIndex.mediaUrl("4aW8mK6wE0Y")!!.startsWith("https://"))
    }

    @Test
    fun reportsWorkerAvailabilityFromHttpAndSchemaResults() {
        assertEquals("Unavailable · HTTP 404", CommunityCanvasIndex.availabilityStatus(404, null))
        assertEquals("Unavailable · network request failed", CommunityCanvasIndex.availabilityStatus(-1, null))
        assertEquals("Unavailable · invalid index response", CommunityCanvasIndex.availabilityStatus(200, null))
        assertEquals("Available · 0 tracks", CommunityCanvasIndex.availabilityStatus(200, emptyList()))
    }
}
