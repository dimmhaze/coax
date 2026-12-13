package app.daze.night.desktop

import app.daze.night.data.innertube.StreamResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopPremiumAudioPolicyTest {

    @Test
    fun premiumAudioIsRequestedOnlyWhenPreferredAndSignedIn() {
        assertFalse(DesktopPremiumAudioPolicy.shouldRequest(preferred = false, signedIn = false))
        assertFalse(DesktopPremiumAudioPolicy.shouldRequest(preferred = false, signedIn = true))
        assertFalse(DesktopPremiumAudioPolicy.shouldRequest(preferred = true, signedIn = false))
        assertTrue(DesktopPremiumAudioPolicy.shouldRequest(preferred = true, signedIn = true))
    }

    @Test
    fun desktopStreamResolverReadsThePreferenceAndCurrentYouTubeSession() {
        val previousPreference = DesktopPlayerSettings.youtubePremiumAudio.value
        val previousSession = DesktopYouTubeAuth.session
        try {
            DesktopPlayerSettings.setYoutubePremiumAudio(true)
            DesktopYouTubeAuth.adopt(null)
            assertFalse(StreamResolver.premiumAudio())

            DesktopYouTubeAuth.adopt(DesktopYouTubeAuth.Session(cookie = "SAPISID=desktop-test"))
            assertTrue(StreamResolver.premiumAudio())

            DesktopPlayerSettings.setYoutubePremiumAudio(false)
            assertFalse(StreamResolver.premiumAudio())
        } finally {
            DesktopYouTubeAuth.adopt(previousSession)
            DesktopPlayerSettings.setYoutubePremiumAudio(previousPreference)
        }
    }

    @Test
    fun preferencePersistsAndIsIncludedInDesktopBackups() {
        val store = DesktopPersistence()
        val previous = store.boolean("youtube_premium_audio", false)
        try {
            DesktopPlayerSettings.setYoutubePremiumAudio(!previous)
            assertEquals(!previous, DesktopPersistence().boolean("youtube_premium_audio", false))
            assertNotNull(DesktopDataTransfer.snapshot().settings["desktop.youtube_premium_audio"])
        } finally {
            DesktopPlayerSettings.setYoutubePremiumAudio(previous)
        }
    }
}
