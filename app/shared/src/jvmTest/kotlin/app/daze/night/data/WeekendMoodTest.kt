package app.daze.night.data

import app.daze.night.data.model.TopPickMood
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeekendMoodTest {
    @Test
    fun weekendMoodOnlyOnSaturdaysAndSundays() {
        val wednesday = LocalDateTime.of(2026, 12, 16, 21, 0)
        val saturday = LocalDateTime.of(2026, 12, 19, 21, 0)
        assertFalse(TopPickMood.WEEKEND in TopPicks.moodsFor(wednesday))
        assertTrue(TopPickMood.WEEKEND in TopPicks.moodsFor(saturday))
        repeat(200) { assertTrue(TopPicks.moodFor(wednesday) != TopPickMood.WEEKEND) }
    }
}
