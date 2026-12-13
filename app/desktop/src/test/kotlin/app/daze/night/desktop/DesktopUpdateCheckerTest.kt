package app.daze.night.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import java.net.URI

class DesktopUpdateCheckerTest {

    @Test
    fun installerSuffixesMatchPublishedPackageNames() {
        assertEquals(
            listOf("-Windows-x64.exe", "-Windows-x64.msi"),
            DesktopUpdateChecker.installerSuffixes("Windows 11", "amd64"),
        )
        assertEquals(
            listOf("-Linux-x64.deb", "-Linux-x64.rpm"),
            DesktopUpdateChecker.installerSuffixes("Linux", "amd64"),
        )
        assertEquals(
            listOf("-macOS-arm64.dmg"),
            DesktopUpdateChecker.installerSuffixes("Mac OS X", "aarch64"),
        )
        assertEquals(
            listOf("-macOS-x64.dmg"),
            DesktopUpdateChecker.installerSuffixes("Mac OS X", "x86_64"),
        )
        assertEquals(emptyList(), DesktopUpdateChecker.installerSuffixes("FreeBSD", "amd64"))
    }

    @Test
    fun doesNotOfferX64PackagesToUnsupportedArchitectures() {
        assertEquals(emptyList(), DesktopUpdateChecker.installerSuffixes("Windows 11", "aarch64"))
        assertEquals(emptyList(), DesktopUpdateChecker.installerSuffixes("Linux", "aarch64"))
    }

    @Test
    fun acceptsOnlyDazeReleaseAssetUrls() {
        assertTrue(DesktopUpdateChecker.isDazeReleaseAsset(URI("https://github.com/stillrever/daze/releases/download/v1.0.1/daze.msi")))
        assertFalse(DesktopUpdateChecker.isDazeReleaseAsset(URI("http://github.com/stillrever/daze/releases/download/v1.0.1/daze.msi")))
        assertFalse(DesktopUpdateChecker.isDazeReleaseAsset(URI("https://example.com/stillrever/daze/releases/download/v1.0.1/daze.msi")))
        assertFalse(DesktopUpdateChecker.isDazeReleaseAsset(URI("https://github.com@evil.example/stillrever/daze/releases/download/v1.0.1/daze.msi")))
    }
}
