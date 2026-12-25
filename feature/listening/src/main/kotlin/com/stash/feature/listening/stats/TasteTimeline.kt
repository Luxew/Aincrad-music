package com.stash.feature.listening.stats

import com.stash.core.common.primaryArtist
import com.stash.core.data.db.dao.ArtistDayRow
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.genre.ArtistWeight
import com.stash.core.data.genre.GenreShare
import com.stash.core.data.genre.TopGenresCalculator
import java.time.LocalDate
import java.time.YearMonth

/** One artist's part of a month's listens, 0..1. */
data class ArtistShare(val key: String, val name: String, val plays: Int, val share: Double)

/** A month of [TasteTimeline]: who was heard most, and the genre when enough of the month has a known one. */
data class TasteMonth(val month: YearMonth, val plays: Int, val artists: List<ArtistShare>, val genre: GenreShare?)

/** An artist whose part of the listening changed from [before] to [now] (shares, 0..1). */
data class TasteShift(val name: String, val before: Double, val now: Double)

/**
 * How the listener's taste moves from one month to the next, worked out from each artist's listens per day alone (no SQL,
 * no clock). Months are compared by share, not by count, so a month still under way can be read against a whole one.
 */
data class TasteTimeline(
    /** Oldest first; a month with too few listens is left out. */
    val months: List<TasteMonth> = emptyList(),
    /** Between the last two of [months]: the artist that grew most and the one that faded most. */
    val rising: TasteShift? = null,
    val fading: TasteShift? = null,
) {
    /** One month alone shows no change. */
    val isShowable: Boolean get() = months.size >= 2

    companion object {
        /** Months looked back on, this one included. */
        const val MONTHS = 6

        /** A month needs as many listens as a recap ([com.stash.feature.listening.recap.RecapAvailability.MIN_PLAYS]). */
        const val MIN_PLAYS = 20

        /** Artists named per month. */
        const val ARTISTS = 3

        /** A change under five points of the listening is noise. */
        const val MIN_SHIFT = 0.05

        val EMPTY = TasteTimeline()

        /** The first day read: the 1st of the oldest month. */
        fun firstDay(today: Long): Long =
            YearMonth.from(LocalDate.ofEpochDay(today)).minusMonths(MONTHS - 1L).atDay(1).toEpochDay()

        fun compute(rows: Collection<ArtistDayRow>, genres: ArtistGenreIndex, today: Long): TasteTimeline {
            val from = firstDay(today)
            // A song with no artist says nothing about taste.
            val byMonth = rows.filter { it.day in from..today && it.artist.isNotBlank() }.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.day)) }
            // Every artist's share, not just the ones shown: a riser can come from outside the top.
            val shares = byMonth.mapValues { (_, r) -> sharesOf(r) }.filterValues { all -> all.sumOf { it.plays } >= MIN_PLAYS }
            val months = shares.keys.sorted().map { month ->
                val all = shares.getValue(month)
                val top = TopGenresCalculator.compute(byMonth.getValue(month).map { ArtistWeight(it.artist, it.plays.toLong()) }, genres, 1)
                TasteMonth(month, all.sumOf { it.plays }, all.take(ARTISTS), top.items.firstOrNull()?.takeIf { top.isShowable })
            }
            if (months.size < 2) return TasteTimeline(months)

            val before = shares.getValue(months[months.size - 2].month).associateBy { it.key }
            val now = shares.getValue(months.last().month).associateBy { it.key }
            val shifts = (before.keys + now.keys).map { key ->
                TasteShift((now[key] ?: before.getValue(key)).name, before[key]?.share ?: 0.0, now[key]?.share ?: 0.0)
            }.sortedBy { it.name }
            return TasteTimeline(
                months = months,
                rising = shifts.maxByOrNull { it.now - it.before }?.takeIf { it.now - it.before >= MIN_SHIFT },
                fading = shifts.minByOrNull { it.now - it.before }?.takeIf { it.before - it.now >= MIN_SHIFT },
            )
        }

        /** One entry per main act, most played first, the name as the most played credit writes it. */
        private fun sharesOf(rows: List<ArtistDayRow>): List<ArtistShare> {
            val total = rows.sumOf { it.plays }
            return rows.groupBy { ListeningInsights.artistKey(it.artist) }
                .map { (key, r) ->
                    val name = r.groupBy { it.artist.primaryArtist() }.entries
                        .maxWith(compareBy<Map.Entry<String, List<ArtistDayRow>>> { e -> e.value.sumOf { it.plays } }.thenByDescending { it.key }).key
                    val plays = r.sumOf { it.plays }
                    ArtistShare(key, name, plays, plays.toDouble() / total)
                }
                .sortedWith(compareByDescending<ArtistShare> { it.plays }.thenBy { it.name })
        }
    }
}
