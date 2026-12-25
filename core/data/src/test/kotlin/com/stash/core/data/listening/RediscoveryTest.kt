package com.stash.core.data.listening

import com.stash.core.data.db.dao.SongDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a song counts as rediscovered (docs/HISTORIAL_LOCAL.md). */
class RediscoveryTest {

    private val month = DayRange(1_000, 1_029)

    private fun comebacks(vararg days: SongDay, range: DayRange = month) = Rediscovery.comebacks(days.toList(), range)

    @Test fun `a song back after ninety days and heard three times since is rediscovered`() {
        val c = comebacks(SongDay(1, 800, 9), SongDay(1, 1_005, 1), SongDay(1, 1_010, 2)).single()
        assertEquals(Rediscovery.Comeback(trackId = 1, lastDay = 800, returnedDay = 1_005, plays = 3), c)
        assertEquals(205, c.awayDays)
    }

    @Test fun `eighty-nine days away, two plays, or no earlier listen is not a comeback`() {
        assertTrue(comebacks(SongDay(1, 916, 1), SongDay(1, 1_005, 5)).isEmpty())
        assertEquals(90, comebacks(SongDay(1, 915, 1), SongDay(1, 1_005, 5)).single().awayDays)
        assertTrue(comebacks(SongDay(1, 800, 1), SongDay(1, 1_005, 2)).isEmpty())
        assertTrue(comebacks(SongDay(1, 1_005, 20)).isEmpty())
    }

    @Test fun `only a return inside the range counts, and only its plays up to the range's end`() {
        // It came back the week before the range: nothing new in it.
        assertTrue(comebacks(SongDay(1, 800, 1), SongDay(1, 995, 1), SongDay(1, 1_005, 5)).isEmpty())
        // Gone again long before, back in the range, more plays after it.
        assertEquals(3, comebacks(SongDay(1, 800, 1), SongDay(1, 1_020, 3), SongDay(1, 1_040, 7)).single().plays)
    }

    @Test fun `in a long range the gap can be inside it, and the latest comeback counts`() {
        val c = comebacks(
            SongDay(1, 0, 4), SongDay(1, 200, 3), SongDay(1, 500, 1), SongDay(1, 501, 3),
            range = DayRange(0, 1_029),
        ).single()
        assertEquals(500L, c.returnedDay)
        assertEquals(4, c.plays)
    }

    @Test fun `most played since coming first, the longest away on a tie, whatever the order of the days`() {
        val days = listOf(
            SongDay(1, 1_005, 3), SongDay(1, 900, 1),
            SongDay(2, 700, 1), SongDay(2, 1_006, 3),
            SongDay(3, 1_007, 8), SongDay(3, 850, 1),
        )
        assertEquals(listOf(3L, 2L, 1L), Rediscovery.comebacks(days, month).map { it.trackId })
        assertEquals(listOf(3L, 2L, 1L), Rediscovery.comebacks(days.reversed(), month).map { it.trackId })
    }
}
