package com.stash.feature.listening.recap

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.listening.ListeningRange
import kotlinx.coroutines.test.runTest
import com.stash.feature.listening.TestWords
import org.junit.Test
import java.time.LocalDate

/** Which recap Home's door and Your listening's banner offer, and the period's words. */
class RecapAvailabilityTest {

    private val en = TestWords.english()

    private fun month(y: Int, m: Int) = RecapPeriod.MonthOf(y, m)
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private fun weekOf(y: Int, m: Int, day: Int) = RecapPeriod.WeekOf.of(d(y, m, day))

    @Test fun `mid month the door offers this month so far`() {
        assertThat(RecapAvailability.doorCandidates(d(2026, 10, 18))).containsExactly(month(2026, 10))
        assertThat(RecapAvailability.doorCandidates(d(2026, 10, 8))).containsExactly(month(2026, 10))
    }

    @Test fun `a month's first week offers last month first, then this month`() {
        assertThat(RecapAvailability.doorCandidates(d(2026, 11, 1))).containsExactly(month(2026, 10), month(2026, 11)).inOrder()
        assertThat(RecapAvailability.doorCandidates(d(2026, 11, 7))).containsExactly(month(2026, 10), month(2026, 11)).inOrder()
    }

    @Test fun `December 1 to January 15 the year comes first`() {
        assertThat(RecapAvailability.doorCandidates(d(2026, 11, 29))).containsExactly(month(2026, 11))
        assertThat(RecapAvailability.doorCandidates(d(2026, 12, 1)))
            .containsExactly(RecapPeriod.YearOf(2026), month(2026, 11), weekOf(2026, 11, 24), month(2026, 12)).inOrder()
        assertThat(RecapAvailability.doorCandidates(d(2026, 12, 20)))
            .containsExactly(RecapPeriod.YearOf(2026), month(2026, 12)).inOrder()
        // January: the year just ended, and December in the first week.
        assertThat(RecapAvailability.doorCandidates(d(2027, 1, 3)))
            .containsExactly(RecapPeriod.YearOf(2026), month(2026, 12), month(2027, 1)).inOrder()
        assertThat(RecapAvailability.doorCandidates(d(2027, 1, 15)).first()).isEqualTo(RecapPeriod.YearOf(2026))
        assertThat(RecapAvailability.doorCandidates(d(2027, 1, 16))).containsExactly(month(2027, 1))
    }

    @Test fun `Monday to Wednesday the door offers last week before this month`() {
        val last = weekOf(2026, 10, 7) // Oct 5 - 11
        for (day in 12..14) {
            assertThat(RecapAvailability.doorCandidates(d(2026, 10, day))).containsExactly(last, month(2026, 10)).inOrder()
        }
        assertThat(RecapAvailability.doorCandidates(d(2026, 10, 15))).containsExactly(month(2026, 10))
        // Last month's own first week keeps last month first.
        assertThat(RecapAvailability.doorCandidates(d(2026, 11, 2)))
            .containsExactly(month(2026, 10), weekOf(2026, 10, 26), month(2026, 11)).inOrder()
    }

    @Test fun `the first candidate with twenty listens wins`() = runTest {
        val plays = mapOf<RecapPeriod, Int>(month(2026, 10) to 19, month(2026, 11) to 20)
        val c = RecapAvailability.doorCandidates(d(2026, 11, 3))
        assertThat(RecapAvailability.firstQualifying(c) { plays[it] ?: 0 }).isEqualTo(month(2026, 11))
        assertThat(RecapAvailability.firstQualifying(c) { 5 }).isNull()
        // A year with too few listens falls back to the months.
        val dec = RecapAvailability.doorCandidates(d(2026, 12, 10))
        assertThat(RecapAvailability.firstQualifying(dec) { if (it is RecapPeriod.YearOf) 3 else 25 }).isEqualTo(month(2026, 12))
    }

    @Test fun `the banner offers the year for 12 months and All time`() {
        assertThat(RecapAvailability.bannerCandidates(d(2026, 10, 18), ListeningRange.Months12)).containsExactly(RecapPeriod.YearOf(2026))
        assertThat(RecapAvailability.bannerCandidates(d(2027, 1, 10), ListeningRange.AllTime)).containsExactly(RecapPeriod.YearOf(2026))
        assertThat(RecapAvailability.bannerCandidates(d(2026, 10, 18), ListeningRange.Days30)).containsExactly(month(2026, 10))
    }

    @Test fun `the banner offers a week for 7 days, last week's until Wednesday, and the month when neither has enough`() {
        assertThat(RecapAvailability.bannerCandidates(d(2026, 12, 2), ListeningRange.Days7))
            .containsExactly(weekOf(2026, 11, 25), weekOf(2026, 12, 2), month(2026, 11), month(2026, 12)).inOrder()
        assertThat(RecapAvailability.bannerCandidates(d(2026, 12, 3), ListeningRange.Days7))
            .containsExactly(weekOf(2026, 12, 3), weekOf(2026, 11, 26), month(2026, 11), month(2026, 12)).inOrder()
    }

    @Test fun `a week runs Monday to Sunday and has one name across New Year`() {
        val w = weekOf(2027, 1, 1) // Friday
        assertThat(w).isEqualTo(RecapPeriod.WeekOf(2026, 53))
        assertThat(w).isEqualTo(weekOf(2026, 12, 28))
        assertThat(w).isEqualTo(weekOf(2027, 1, 3))
        assertThat(weekOf(2027, 1, 4)).isEqualTo(RecapPeriod.WeekOf(2027, 1))
        assertThat(w.fullRange().fromDay).isEqualTo(d(2026, 12, 28).toEpochDay())
        assertThat(w.fullRange().toDay).isEqualTo(d(2027, 1, 3).toEpochDay())
        assertThat(w.dayRange(d(2026, 12, 30).toEpochDay()).toDay).isEqualTo(d(2026, 12, 30).toEpochDay())
    }

    @Test fun `a week is named by its days`() {
        val w = weekOf(2026, 10, 14)
        assertThat(w.title(d(2026, 10, 18).toEpochDay(), en)).isEqualTo("Your week so far")
        assertThat(w.title(d(2026, 10, 19).toEpochDay(), en)).isEqualTo("Your week of Oct 12")
        assertThat(w.title(d(2027, 2, 1).toEpochDay(), en)).isEqualTo("Your week of Oct 12, 2026")
        assertThat(w.name(en)).isEqualTo("Oct 12 – Oct 18")
        assertThat(w.longName(en)).isEqualTo("Oct 12, 2026 – Oct 18, 2026")
        assertThat(w.headline(en)).isEqualTo("Your week")
        assertThat(month(2026, 10).headline(en)).isEqualTo("October")
    }

    @Test fun `titles say so far while the period is running`() {
        val today = d(2026, 10, 18).toEpochDay()
        assertThat(month(2026, 10).title(today, en)).isEqualTo("Your October so far")
        assertThat(month(2026, 9).title(today, en)).isEqualTo("Your September")
        assertThat(RecapPeriod.YearOf(2026).title(today, en)).isEqualTo("Your 2026 so far")
        assertThat(RecapPeriod.YearOf(2026).title(d(2026, 12, 2).toEpochDay(), en)).isEqualTo("Your 2026")
        assertThat(RecapPeriod.YearOf(2025).title(today, en)).isEqualTo("Your 2025")
        assertThat(month(2026, 10).longName(en)).isEqualTo("October 2026")
    }

    @Test fun `periods round-trip through the route`() {
        assertThat(RecapPeriod.fromRoute("month", 2026, 10)).isEqualTo(month(2026, 10))
        assertThat(RecapPeriod.fromRoute("year", 2026, 0)).isEqualTo(RecapPeriod.YearOf(2026))
        assertThat(RecapPeriod.fromRoute("month", 2026, 13)).isNull()
        assertThat(RecapPeriod.fromRoute("month", 0, 3)).isNull()
        assertThat(RecapPeriod.fromRoute("week", 2026, 53)).isEqualTo(RecapPeriod.WeekOf(2026, 53))
        assertThat(RecapPeriod.fromRoute("week", 2027, 53)).isNull() // 2027 has 52
        assertThat(RecapPeriod.fromRoute("week", 2026, 0)).isNull()
        assertThat(RecapPeriod.fromRoute("day", 2026, 1)).isNull()
        for (p in listOf(month(2026, 2), RecapPeriod.YearOf(2026), RecapPeriod.WeekOf(2026, 2))) {
            assertThat(RecapPeriod.fromRoute(p.kind, p.year, p.monthArg)).isEqualTo(p)
        }
    }

    @Test fun `December and January boundaries of month ranges`() {
        val jan15 = d(2027, 1, 15).toEpochDay()
        val dec = month(2026, 12).dayRange(jan15)
        assertThat(dec.fromDay).isEqualTo(d(2026, 12, 1).toEpochDay())
        assertThat(dec.toDay).isEqualTo(d(2026, 12, 31).toEpochDay())
        assertThat(RecapPeriod.YearOf(2026).dayRange(jan15).length).isEqualTo(365)
        assertThat(month(2027, 1).inProgress(jan15)).isTrue()
        assertThat(month(2026, 12).inProgress(jan15)).isFalse()
    }

    @Test fun `past recaps list the last four weeks, then every month with twenty listens, newest first, then finished years`() {
        fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
        val counts = listOf(
            day(2025, 12, 3) to 25, // a qualifying month in a finished year
            day(2026, 8, 9) to 12, day(2026, 8, 20) to 7, // August: 19, not enough
            day(2026, 9, 2) to 40, // its week is too long ago
            day(2026, 10, 1) to 20, // the week of Sep 28
            day(2026, 10, 7) to 19, // one short
            day(2026, 10, 18) to 21, // this month so far
        )
        val past = RecapAvailability.pastRecaps(counts, d(2026, 10, 18))
        assertThat(past.map { it.period }).containsExactly(
            weekOf(2026, 10, 18), weekOf(2026, 10, 1),
            month(2026, 10), month(2026, 9), month(2025, 12), RecapPeriod.YearOf(2025),
        ).inOrder()
        assertThat(past.map { it.plays }.take(3)).containsExactly(21, 20, 60).inOrder()
        // This year isn't finished: no "2026" tile yet.
        assertThat(past.map { it.period }).doesNotContain(RecapPeriod.YearOf(2026))
    }

    @Test fun `door subtitles use a short time`() {
        assertThat(shortTime(47 * 60_000L, en)).isEqualTo("47 min")
        assertThat(shortTime(11 * 3_600_000L + 20 * 60_000L, en)).isEqualTo("11 h")
        assertThat(shortTime(11 * 3_600_000L + 40 * 60_000L, en)).isEqualTo("11 h")
    }

    @Test fun `a door's line tells the time and the number one, or the listens without a time`() {
        val offer = RecapOffer(month(2026, 10), soFar = true, plays = 60, listenedMs = 11 * 3_600_000L, estimated = false, topSong = "Garden", art = null)
        assertThat(offer.subtitle(en)).isEqualTo("11 h · #1 Garden")
        assertThat(offer.copy(estimated = true).subtitle(en)).isEqualTo("about 11 h · #1 Garden")
        assertThat(offer.copy(listenedMs = 0, topSong = null).subtitle(en)).isEqualTo("60 plays")
    }
}
