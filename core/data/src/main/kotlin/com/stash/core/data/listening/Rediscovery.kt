package com.stash.core.data.listening

import com.stash.core.data.db.dao.SongDay
import com.stash.core.data.db.entity.TrackEntity

/** A song that came back: not heard for [awayDays] days, then [plays] times from [returnedDay] to the end of the range. */
data class RediscoveredSong(val track: TrackEntity, val returnedDay: Long, val awayDays: Int, val plays: Int)

/**
 * Finds the songs a period brought back, from each song's listening days alone (no SQL, no clock).
 */
object Rediscovery {

    /** A song counts as gone after this many days without it (about three months). */
    const val AWAY_DAYS = 90

    /** It is back once it was heard this often since: one stray play in a shuffle isn't a comeback. */
    const val MIN_PLAYS = 3

    /** [trackId] was last heard on [lastDay], then again from [returnedDay] on, [plays] times until the range ends. */
    data class Comeback(val trackId: Long, val lastDay: Long, val returnedDay: Long, val plays: Int) {
        val awayDays: Int get() = (returnedDay - lastDay).toInt()
    }

    /**
     * The songs that returned within [range] after [AWAY_DAYS] days or more: most played since then first, the longest
     * away on a tie. [days] is every song's listening days up to the end of the range, in any order; a song's latest
     * comeback counts when it had several.
     */
    fun comebacks(days: Collection<SongDay>, range: DayRange): List<Comeback> {
        // Most songs were not heard in the range at all: only the others are looked at day by day.
        val inRange = days.filter { it.day in range }.mapTo(HashSet()) { it.trackId }
        return days.filter { it.trackId in inRange }
            .groupBy { it.trackId }
            .mapNotNull { (trackId, heard) ->
                val sorted = heard.filter { it.day <= range.toDay }.sortedBy { it.day }
                val at = (1 until sorted.size).lastOrNull { i ->
                    sorted[i].day in range && sorted[i].day - sorted[i - 1].day >= AWAY_DAYS
                } ?: return@mapNotNull null
                Comeback(trackId, sorted[at - 1].day, sorted[at].day, sorted.drop(at).sumOf { it.plays })
                    .takeIf { it.plays >= MIN_PLAYS }
            }
            .sortedWith(compareByDescending<Comeback> { it.plays }.thenByDescending { it.awayDays }.thenBy { it.trackId })
    }
}
