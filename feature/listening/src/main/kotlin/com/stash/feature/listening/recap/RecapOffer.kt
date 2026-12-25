package com.stash.feature.listening.recap

import com.stash.core.data.listening.ListeningHistoryRepository
import com.stash.feature.listening.ListeningLabels
import com.stash.feature.listening.ListeningWords
import com.stash.feature.listening.R
import com.stash.feature.listening.stats.ListeningInsights
import kotlinx.coroutines.flow.first

/**
 * A recap worth offering (Home's Recap door, Your listening's banner): the period, what its title and
 * its short line ([subtitle]) are made of, and the #1 song's cover for the card's art and tint.
 */
data class RecapOffer(
    val period: RecapPeriod,
    /** Whether the door says "Your October so far" rather than "Your October" ([RecapPeriod.soFar]). */
    val soFar: Boolean,
    val plays: Int,
    val listenedMs: Long,
    /** Some of [listenedMs] is estimated from song length: "about". */
    val estimated: Boolean,
    /** The #1 song's title, or null when there is none. */
    val topSong: String?,
    val art: ArtModel?,
) {
    /** "11 h · #1 Garden"; the listens instead of the time when that isn't known. */
    fun subtitle(words: ListeningWords): String = listOfNotNull(
        if (listenedMs > 0) {
            ListeningLabels.aboutTime(shortTime(listenedMs, words), estimated, words)
        } else {
            ListeningLabels.plays(plays, words)
        },
        topSong?.let { words.text(R.string.recap_door_top_song, it) },
    ).joinToString(" · ")
}

/**
 * The first of [candidates] with enough listens for a recap, as an offer; null when none
 * qualifies. One totals read per candidate tried, then the winner's top songs.
 */
internal suspend fun readRecapOffer(
    history: ListeningHistoryRepository,
    candidates: List<RecapPeriod>,
    today: Long,
): RecapOffer? {
    var plays = 0
    var listenedMs = 0L
    var estimated = false
    val period = RecapAvailability.firstQualifying(candidates) { p ->
        val totals = history.observeTotals(p.dayRange(today)).first()
        plays = totals.plays
        listenedMs = totals.listenedMs
        estimated = totals.estimatedPlays > 0
        totals.plays
    } ?: return null
    val top = ListeningInsights.mergeSameSongs(
        history.observeTopTracks(period.dayRange(today), ListeningInsights.SCAN_LIMIT).first(),
    ).firstOrNull()
    return RecapOffer(period, period.soFar(today), plays, listenedMs, estimated, top?.displayTitle, top?.art())
}

/** A door-sized time: "47 min", "11 h" (whole hours, never more than the screens' exact time says). */
internal fun shortTime(ms: Long, words: ListeningWords): String {
    val minutes = ((ms + 30_000) / 60_000).coerceAtLeast(1)
    return if (minutes < 60) {
        words.text(R.string.listening_time_minutes, words.number(minutes))
    } else {
        words.text(R.string.listening_time_hours, words.number(minutes / 60))
    }
}
