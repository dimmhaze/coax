package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertTrue

/** Codec parity with Android, asserted rather than assumed. */
class DesktopCodecParityTest {

    @Test
    fun `every codec the android build plays is decodable here`() {
        val missing = DesktopCodecs.missing()
        assertTrue(
            missing.isEmpty(),
            "this FFmpeg build cannot decode ${missing.joinToString()}, so those tracks would be declined",
        )
    }

    @Test
    fun `the e-ac-3 core of an atmos source can be decoded to pcm`() {
        // This does not claim native bitstream output: the Desktop engine currently downmixes to stereo.
        assertTrue(DesktopCodecs.canDecodeAtmosSource, "no E-AC-3 decoder, so Atmos stays declined")
    }

    @Test
    fun `an unknown codec is reported missing rather than assumed present`() {
        // The probe has to be capable of saying no, or the parity assertion above would pass on a
        // build with nothing in it at all.
        assertTrue(!DesktopCodecs.canDecode("definitely-not-a-codec"))
    }
}
