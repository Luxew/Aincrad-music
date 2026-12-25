package com.stash.feature.listening.stats

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.ArtistDayRow
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.genre.WeightedGenre
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** How a listener's taste moves from month to month (docs/HISTORIAL_LOCAL.md). */
class TasteTimelineTest {

    private val today = day(2026, 10, 18)

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun plays(y: Int, m: Int, d: Int, artist: String, n: Int) = ArtistDayRow(day(y, m, d), artist, n)
    private fun timeline(vararg rows: ArtistDayRow, genres: ArtistGenreIndex = ArtistGenreIndex.EMPTY) =
        TasteTimeline.compute(rows.toList(), genres, today)

    @Test fun `each month names its three most played artists with their share`() {
        val t = timeline(
            plays(2026, 9, 3, "Nujabes", 20), plays(2026, 9, 9, "Nujabes", 10), plays(2026, 9, 9, "LiSA", 10),
            plays(2026, 10, 2, "LiSA", 10), plays(2026, 10, 2, "Radiohead", 6), plays(2026, 10, 3, "Bad Bunny", 3), plays(2026, 10, 4, "Nujabes", 1),
        )
        assertThat(t.months.map { it.month }).containsExactly(YearMonth.of(2026, 9), YearMonth.of(2026, 10)).inOrder()
        assertThat(t.months[0].artists.map { it.name to it.share }).containsExactly("Nujabes" to 0.75, "LiSA" to 0.25).inOrder()
        assertThat(t.months[1].plays).isEqualTo(20)
        assertThat(t.months[1].artists.map { it.name }).containsExactly("LiSA", "Radiohead", "Bad Bunny").inOrder()
        assertThat(t.isShowable).isTrue()
    }

    @Test fun `the riser and the fader compare shares, even for artists outside a month's top`() {
        val t = timeline(
            plays(2026, 9, 3, "Nujabes", 60), plays(2026, 9, 9, "LiSA", 40),
            plays(2026, 10, 2, "LiSA", 10), plays(2026, 10, 3, "Radiohead", 10), // half the month so far each
        )
        assertThat(t.rising).isEqualTo(TasteShift("Radiohead", 0.0, 0.5))
        assertThat(t.fading).isEqualTo(TasteShift("Nujabes", 0.6, 0.0))
    }

    @Test fun `the same listening twice shifts nothing`() {
        val t = timeline(
            plays(2026, 9, 3, "Nujabes", 50), plays(2026, 9, 9, "LiSA", 50),
            plays(2026, 10, 2, "Nujabes", 13), plays(2026, 10, 3, "LiSA", 12),
        )
        assertThat(t.months).hasSize(2)
        assertThat(t.rising).isNull()
        assertThat(t.fading).isNull()
    }

    @Test fun `a month under twenty listens is left out, and one month alone shows nothing`() {
        val t = timeline(plays(2026, 8, 3, "Nujabes", 19), plays(2026, 10, 2, "LiSA", 20))
        assertThat(t.months.map { it.month }).containsExactly(YearMonth.of(2026, 10))
        assertThat(t.isShowable).isFalse()
        assertThat(TasteTimeline.compute(emptyList(), ArtistGenreIndex.EMPTY, today)).isEqualTo(TasteTimeline.EMPTY)
    }

    @Test fun `six months are looked back on, this one included`() {
        assertThat(TasteTimeline.firstDay(today)).isEqualTo(day(2026, 5, 1))
        assertThat(TasteTimeline.firstDay(day(2027, 1, 31))).isEqualTo(day(2026, 8, 1))
        val t = timeline(plays(2026, 4, 30, "Nujabes", 90), plays(2026, 5, 1, "LiSA", 20), plays(2026, 10, 18, "LiSA", 20))
        assertThat(t.months.map { it.month }).containsExactly(YearMonth.of(2026, 5), YearMonth.of(2026, 10)).inOrder()
    }

    @Test fun `credits of one main act count together, as in the Library`() {
        val t = timeline(plays(2026, 10, 1, "Drake", 12), plays(2026, 10, 2, "drake, Rihanna", 8), plays(2026, 9, 1, "Drake", 20))
        assertThat(t.months.last().artists.single().plays).isEqualTo(20)
        assertThat(t.months.last().artists.single().name).isEqualTo("Drake")
    }

    @Test fun `songs with no artist are left out of the month`() {
        val t = timeline(plays(2026, 9, 1, "LiSA", 20), plays(2026, 10, 1, " ", 50), plays(2026, 10, 2, "LiSA", 20))
        assertThat(t.months.last().plays).isEqualTo(20)
        assertThat(t.months.last().artists.single().share).isEqualTo(1.0)
    }

    @Test fun `a month has a genre only when half of its listening has a known one`() {
        val genres = ArtistGenreIndex.of(mapOf("Nujabes" to listOf(WeightedGenre("jazz", 1f))))
        val t = timeline(
            plays(2026, 9, 3, "Nujabes", 9), plays(2026, 9, 9, "LiSA", 11),
            plays(2026, 10, 2, "Nujabes", 12), plays(2026, 10, 3, "LiSA", 8),
            genres = genres,
        )
        assertThat(t.months[0].genre).isNull()
        assertThat(t.months[1].genre?.key).isEqualTo("jazz")
    }
}
