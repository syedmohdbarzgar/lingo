package org.token.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.token.english.core.common.TimeUtil

class TimeUtilTest {

    @Test
    fun `dateKey walks one day back across year boundary`() {
        // Deterministic assertions (dateKey itself is timezone-dependent by design)
        assertEquals(20251231, TimeUtil.previousDateKey(20260101))
        assertEquals(20260301, TimeUtil.previousDateKey(20260302))
        assertTrue(TimeUtil.dateKey(1_759_300_000_000L) in 20250101..20261231)
    }

    @Test
    fun `streak counts consecutive days including today`() {
        val today = TimeUtil.dateKey(1_759_300_000_000L)
        val sessions = setOf(today, TimeUtil.previousDateKey(today))
        val streak = TimeUtil.streakDays(sessions, 1_759_300_000_000L)
        assertEquals(2, streak)
    }

    @Test
    fun `streak is zero when today and yesterday are missing`() {
        val today = TimeUtil.dateKey(1_759_300_000_000L)
        val stale = setOf(20260101, 20260102)
        assertEquals(0, TimeUtil.streakDays(stale, 1_759_300_000_000L))
        assertTrue(TimeUtil.streakDays(emptySet(), 1_759_300_000_000L) == 0)
    }

    @Test
    fun `the greeting calls midnight the night, not the morning`() {
        // The phone that reported it: 12:30 AM, and the top bar said «صبح بخیر» while the status bar
        // beside it said ۱۲:۳۰. Night runs across midnight, which the old inline `hour < 12` forgot.
        assertEquals("شب بخیر", TimeUtil.greetingFa(0))
        assertEquals("شب بخیر", TimeUtil.greetingFa(3))
        assertEquals("شب بخیر", TimeUtil.greetingFa(23))
    }

    @Test
    fun `the greeting's boundaries are 5, 12 and 18`() {
        assertEquals("شب بخیر", TimeUtil.greetingFa(4))
        assertEquals("صبح بخیر", TimeUtil.greetingFa(5))
        assertEquals("صبح بخیر", TimeUtil.greetingFa(11))
        assertEquals("عصر بخیر", TimeUtil.greetingFa(12))
        assertEquals("عصر بخیر", TimeUtil.greetingFa(17))
        assertEquals("شب بخیر", TimeUtil.greetingFa(18))
        // An hour the clock cannot report still gets a greeting, not a crash or a blank: 25 folds to
        // 01:00 and -3 folds to 21:00, so both land in the night half of the day.
        assertEquals("شب بخیر", TimeUtil.greetingFa(25))
        assertEquals("شب بخیر", TimeUtil.greetingFa(-3))
        assertEquals("صبح بخیر", TimeUtil.greetingFa(-19)) // folds to 05:00
    }

    @Test
    fun `streak breaks on a gap`() {
        val today = TimeUtil.dateKey(1_759_300_000_000L)
        val twoDaysAgo = TimeUtil.previousDateKey(TimeUtil.previousDateKey(today))
        val sessions = setOf(today, twoDaysAgo) // yesterday missing
        assertEquals(1, TimeUtil.streakDays(sessions, 1_759_300_000_000L))
    }
}
