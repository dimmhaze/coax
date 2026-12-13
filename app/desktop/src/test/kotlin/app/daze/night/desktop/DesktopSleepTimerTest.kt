package app.daze.night.desktop

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The sleep timer's two modes and the boundary between them.
 *
 * A timer that quietly does not run is indistinguishable from one that has not
 * fired yet, so its state has to be checkable rather than watched.
 */
class DesktopSleepTimerTest {

    @AfterTest
    fun tearDown() = DesktopSleepTimer.cancel()

    @Test
    fun nothingIsSetUntilSomethingStartsIt() {
        DesktopSleepTimer.cancel()
        assertNull(DesktopSleepTimer.minutes.value)
        assertNull(DesktopSleepTimer.remainingMs())
        assertFalse(DesktopSleepTimer.afterTrack.value)
        assertFalse(DesktopSleepTimer.isExpired())
    }

    @Test
    fun aDurationCountsDownFromWhatWasAsked() {
        DesktopSleepTimer.start(30)
        assertEquals(30, DesktopSleepTimer.minutes.value)
        val remaining = DesktopSleepTimer.remainingMs()!!
        // Within a second of the full half hour, and never over it.
        assertTrue(remaining in 29 * 60_000L..30 * 60_000L, "remaining was $remaining")
        assertFalse(DesktopSleepTimer.isExpired())
    }

    @Test
    fun theTwoModesDisplaceEachOther() {
        // Both at once has no meaning: one stops at a time, the other at the end
        // of the track, and the UI shows a single line either way.
        DesktopSleepTimer.start(15)
        DesktopSleepTimer.startAfterTrack()
        assertTrue(DesktopSleepTimer.afterTrack.value)
        assertNull(DesktopSleepTimer.minutes.value)
        assertNull(DesktopSleepTimer.remainingMs())

        DesktopSleepTimer.start(15)
        assertFalse(DesktopSleepTimer.afterTrack.value)
        assertEquals(15, DesktopSleepTimer.minutes.value)
    }

    @Test
    fun cancellingClearsBoth() {
        DesktopSleepTimer.startAfterTrack()
        DesktopSleepTimer.cancel()
        assertFalse(DesktopSleepTimer.afterTrack.value)
        assertNull(DesktopSleepTimer.minutes.value)
    }

    @Test
    fun aTimerOfNoLengthIsRefusedRatherThanFiringAtOnce() {
        assertFailsWith<IllegalArgumentException> { DesktopSleepTimer.start(0) }
        assertFailsWith<IllegalArgumentException> { DesktopSleepTimer.start(-5) }
    }

    @Test
    fun everyPresetIsAUsableDuration() {
        assertEquals(listOf(15, 30, 45, 60), DesktopSleepTimer.presets)
        DesktopSleepTimer.presets.forEach { DesktopSleepTimer.start(it) }
    }

    @Test
    fun fadeVolumeStaysFullUntilTheLastThirtySecondsThenDropsLinearly() {
        assertEquals(1f, DesktopSleepTimer.calculateFadeVolume(30_001L))
        assertEquals(1f, DesktopSleepTimer.calculateFadeVolume(30_000L))
        assertEquals(0.5f, DesktopSleepTimer.calculateFadeVolume(15_000L))
        assertEquals(0f, DesktopSleepTimer.calculateFadeVolume(0L))
        assertEquals(0f, DesktopSleepTimer.calculateFadeVolume(-1L))
    }

    @Test
    fun disabledFadeAndShortTimersUseTheirExpectedVolume() {
        assertEquals(1f, DesktopSleepTimer.calculateFadeVolume(10_000L, fadeOutEnabled = false))
        assertEquals(0.5f, DesktopSleepTimer.calculateFadeVolume(5_000L, fadeDurationMs = 10_000L))
        assertEquals(1f, DesktopSleepTimer.calculateFadeVolume(5_000L, fadeDurationMs = 0L))
    }

    @Test
    fun fadeOutPreferencePersistsAndIsIncludedInDesktopBackups() {
        val previous = DesktopPlayerSettings.sleepTimerFadeOut.value
        try {
            DesktopPlayerSettings.set(DesktopPlayerSettings.sleepTimerFadeOut, !previous)
            assertEquals(!previous, DesktopPlayerSettings.sleepTimerFadeOut.value)
            assertEquals(!previous, DesktopPersistence().boolean("sleep_timer_fade_out", true))
            assertEquals(
                (!previous).toString(),
                DesktopDataTransfer.snapshot().settings["desktop.sleep_timer_fade_out"]?.value,
            )
        } finally {
            DesktopPlayerSettings.set(DesktopPlayerSettings.sleepTimerFadeOut, previous)
        }
    }
}
