package com.stash.core.data.listening

import androidx.annotation.VisibleForTesting
import com.stash.core.data.db.dao.ArtistDayRow
import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.dao.FirstListen
import com.stash.core.data.db.dao.DayCount
import com.stash.core.data.db.dao.HistoryRow
import com.stash.core.data.db.dao.HourCount
import com.stash.core.data.db.dao.ListeningHistoryDao
import com.stash.core.data.db.dao.ListeningTotals
import com.stash.core.data.db.dao.ObsessionRow
import com.stash.core.data.db.dao.SkippedTrackRow
import com.stash.core.data.db.dao.RecentPlayRow
import com.stash.core.data.db.dao.TopAlbumRow
import com.stash.core.data.db.dao.TopArtistRow
import com.stash.core.data.db.dao.TopTrackRow
import com.stash.core.data.home.BecauseYouLikeRepository
import com.stash.core.data.home.HomeShelfStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapLatest
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Where the next History page starts: just older than this listen. */
data class HistoryCursor(val startedAt: Long, val eventId: Long)

/** One History page and the cursor for the next, null when this was the last page. */
data class HistoryPage(val rows: List<HistoryRow>, val next: HistoryCursor?)

/**
 * The single entry point the "Your listening" screens (History, Top songs, Stats, Your Year) read
 * through. It owns "today" (the phone's clock and zone), turns a [ListeningRange] into days, and
 * pages History. What counts: every listen, this phone's and other devices' (see
 * [ListeningHistoryDao]); none of this feeds mixes or play counts.
 *
 * Ranges are resolved once by the caller ([dayRange]) and passed to the observe calls, so a screen
 * that stays open past midnight decides itself when to move "today".
 */
@Singleton
class ListeningHistoryRepository @VisibleForTesting internal constructor(
    private val dao: ListeningHistoryDao,
    private val nowMs: () -> Long,
    private val zone: () -> ZoneId,
    /** Clears the per-artist genre cache with the history ([deleteAll]). */
    private val clearArtistGenres: suspend () -> Unit = {},
    /** Clears Home's saved shelves with the history ([deleteAll]): they were built from it. */
    private val clearHomeShelves: suspend () -> Unit = {},
    /**
     * Drops Home's "Because you like" with any listen, day or range deleted: its rows name a song you played, maybe
     * the one deleted. The artist-level shelves stay (other days still use those artists), as the genre cache does.
     */
    private val forgetSongShelf: suspend () -> Unit = {},
    /** Has the mixes made again from what is left, once days or everything were cleared ([MixesAfterClear]). */
    private val remakeMixes: suspend () -> Unit = {},
) {

    @Inject
    constructor(
        dao: ListeningHistoryDao,
        artistGenreDao: ArtistGenreDao,
        homeShelves: HomeShelfStore,
        mixesAfterClear: MixesAfterClear,
    ) : this(
        dao,
        System::currentTimeMillis,
        { ZoneId.systemDefault() },
        { artistGenreDao.deleteAll() },
        { homeShelves.clear() },
        { homeShelves.delete(BecauseYouLikeRepository.FILE) },
        { mixesAfterClear.remake() },
    )

    /** Today's epoch-day where the phone is now. */
    fun today(): Long = ListeningDay.today(nowMs(), zone())

    suspend fun firstListenDay(): Long? = dao.firstListenDay()

    /** The days [range] covers today ([ListeningRange.AllTime] starts at the first listen). */
    suspend fun dayRange(range: ListeningRange): DayRange {
        val first = if (range == ListeningRange.AllTime) dao.firstListenDay() else null
        return range.toDayRange(today(), first)
    }

    /** The calendar year [year], up to today for the year in progress. */
    fun yearRange(year: Int): DayRange = ListeningRange.year(year, today())

    // ── History ──────────────────────────────────────────────────────

    /**
     * The History page after [cursor] (null = the newest listens), optionally filtered by [query]
     * on title, artist or album (taken literally, case-insensitive for ASCII).
     */
    suspend fun historyPage(cursor: HistoryCursor?, query: String? = null, limit: Int = PAGE_SIZE): HistoryPage {
        require(limit > 0) { "limit must be positive" }
        val rows = dao.historyPage(
            beforeStartedAt = cursor?.startedAt ?: Long.MAX_VALUE,
            beforeId = cursor?.eventId ?: Long.MAX_VALUE,
            pattern = ListeningHistoryDao.likePattern(query),
            limit = limit,
        )
        val next = if (rows.size < limit) null else rows.last().event.let { HistoryCursor(it.startedAt, it.id) }
        return HistoryPage(rows, next)
    }

    /**
     * The History page just newer than [cursor], newest first like [historyPage] (read oldest
     * first, then reversed). [HistoryPage.next] is the cursor for the page after that, newer
     * still, or null when this reached the newest listen.
     */
    suspend fun historyPageNewer(cursor: HistoryCursor, query: String? = null, limit: Int = PAGE_SIZE): HistoryPage {
        require(limit > 0) { "limit must be positive" }
        val rows = dao.historyPageNewer(
            afterStartedAt = cursor.startedAt,
            afterId = cursor.eventId,
            pattern = ListeningHistoryDao.likePattern(query),
            limit = limit,
        )
        val next = if (rows.size < limit) null else rows.last().event.let { HistoryCursor(it.startedAt, it.id) }
        return HistoryPage(rows.asReversed().toList(), next)
    }

    /** Every listen on [day], oldest first, each with its song. */
    suspend fun listensOn(day: Long): List<HistoryRow> = dao.listensOnDays(day, day)

    /** Home's "Recently played": the last [limit] songs heard, newest first, each once. */
    fun observeRecentTracks(limit: Int = RECENT_LIMIT): Flow<List<TopTrackRow>> =
        dao.observeRecentTracks(limit, RECENT_WINDOW)

    /**
     * Home's "Your listening" rail (v83): the albums, playlists, the Liked list and songs heard most recently,
     * newest first, each once ([RecentPlay]), at most [limit]. A playlist card comes with its first covers, the
     * Liked card with the liked songs' count and newest covers (read once per emission, only when on the rail).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecentPlays(limit: Int = RECENT_PLAY_CANDIDATES): Flow<List<RecentPlay>> =
        dao.observeRecentPlays(limit, RECENT_PLAY_WINDOW).mapLatest { found ->
            // Newest first, as the query orders them; ordered again here because an old SQLite (3.8.7, Robolectric's)
            // returned the joined rows out of order (see ListeningHistorySql.RECENT_PLAYS). At most [limit] rows.
            val rows = found.sortedWith(compareByDescending<RecentPlayRow> { it.lastPlayedAt }.thenBy { it.track.id })
            var liked: Pair<Int, List<String>>? = null
            rows.map { row ->
                RecentPlay.of(
                    row,
                    playlistCovers = { dao.playlistCovers(it, RecentPlay.MOSAIC) },
                    liked = { liked ?: (dao.likedCount() to dao.likedCovers(RecentPlay.MOSAIC)).also { liked = it } },
                )
            }
        }

    // ── Live aggregates ──────────────────────────────────────────────

    fun observeDayCounts(range: DayRange): Flow<List<DayCount>> = dao.observeDayCounts(range.fromDay, range.toDay)

    fun observeTopTracks(range: DayRange, limit: Int = TOP_LIMIT): Flow<List<TopTrackRow>> =
        dao.observeTopTracks(range.fromDay, range.toDay, limit)

    fun observeTopArtists(range: DayRange, limit: Int = TOP_LIMIT): Flow<List<TopArtistRow>> =
        dao.observeTopArtists(range.fromDay, range.toDay, limit)

    fun observeTopAlbums(range: DayRange, limit: Int = TOP_LIMIT): Flow<List<TopAlbumRow>> =
        dao.observeTopAlbums(range.fromDay, range.toDay, limit)

    fun observeTotals(range: DayRange): Flow<ListeningTotals> = dao.observeTotals(range.fromDay, range.toDay)

    fun observeHourHistogram(range: DayRange): Flow<List<HourCount>> =
        dao.observeHourHistogram(range.fromDay, range.toDay)

    // ── Your Year ────────────────────────────────────────────────────

    suspend fun yearsWithListens(): List<Int> = dao.yearsWithListens()

    suspend fun newTracksIn(range: DayRange, limit: Int = TOP_LIMIT): List<TopTrackRow> =
        dao.newTracksIn(range.fromDay, range.toDay, limit)

    suspend fun countNewTracksIn(range: DayRange): Int = dao.countNewTracksIn(range.fromDay, range.toDay)

    suspend fun obsession(range: DayRange): ObsessionRow? = dao.obsession(range.fromDay, range.toDay)

    /** Each artist credit's listens per day in [range] (the Recap's calendar of days with an artist). */
    suspend fun artistDays(range: DayRange): List<ArtistDayRow> = dao.artistDays(range.fromDay, range.toDay)

    /** The liked songs played most in [range]. */
    suspend fun topLiked(range: DayRange, limit: Int = TOP_LIMIT): List<TopTrackRow> =
        dao.topLiked(range.fromDay, range.toDay, limit)

    /** How many of [range]'s listens were of songs that are liked now. */
    suspend fun likedPlays(range: DayRange): Int = dao.likedPlays(range.fromDay, range.toDay)

    /** The songs skipped most on the days of [range], as this phone's zone has them now (a skip keeps no local day). */
    suspend fun mostSkipped(range: DayRange, limit: Int = TOP_LIMIT): List<SkippedTrackRow> {
        val zone = zone()
        return dao.mostSkipped(ListeningDay.startOf(range.fromDay, zone), ListeningDay.startOf(range.toDay + 1, zone), limit)
    }

    /**
     * The song that made the clearest comeback in [range] ([Rediscovery]), or null. A song kept as two library rows only
     * counts when neither was heard meanwhile.
     */
    suspend fun rediscovered(range: DayRange): RediscoveredSong? {
        for (c in Rediscovery.comebacks(dao.songDays(range.toDay), range).take(COMEBACKS_CHECKED)) {
            if (dao.otherCopyHeard(c.trackId, c.lastDay, c.returnedDay)) continue
            val track = dao.song(c.trackId) ?: continue
            return RediscoveredSong(track, c.returnedDay, c.awayDays, c.plays)
        }
        return null
    }

    /** The first listen ever of any of [trackIds] (library rows of one song), or null. */
    suspend fun firstListen(trackIds: List<Long>): FirstListen? =
        if (trackIds.isEmpty()) null else dao.firstListen(trackIds.distinct().take(MAX_BIND_IDS))

    // ── Privacy (this phone only) ────────────────────────────────────
    //
    // The figures are read from the events each time, so they are right as soon as the rows are gone. The mixes are
    // stored playlists: clearing days or everything has them made again; one listen waits for the daily refresh.

    suspend fun deleteListen(eventId: Long): Int = dao.deleteEvent(eventId).also { if (it > 0) forgetSongShelf() }

    suspend fun deleteDay(day: Long): Int = deleteRange(DayRange(day, day))

    /** Clears the listens and the skips of [range]. Returns how many listens went. */
    suspend fun deleteRange(range: DayRange): Int {
        val zone = zone()
        val deleted = dao.deleteBetween(
            range.fromDay,
            range.toDay,
            skippedFromMs = ListeningDay.startOf(range.fromDay, zone),
            skippedUntilMs = ListeningDay.startOf(range.toDay + 1, zone),
        )
        if (deleted > 0) {
            forgetSongShelf()
            remakeMixes()
        }
        return deleted
    }

    /**
     * Clears every listen and skip, and the genre cache with them: its artist names are a list of what was
     * listened to. Home's saved shelves go too ("New from your artists" names your artists, "Because
     * you like" your songs). (A listen, day or range delete leaves the genre cache and the artist-level
     * shelves, as other days still use those artists, and drops only "Because you like".)
     */
    suspend fun deleteAll(): Int {
        val deleted = dao.deleteAll()
        clearArtistGenres()
        clearHomeShelves()
        if (deleted > 0) remakeMixes()
        return deleted
    }

    companion object {
        /** History page size; the UI prefetches when it nears the end. */
        const val PAGE_SIZE = 200

        /** Top lists stop here. */
        const val TOP_LIMIT = 100

        /** Comebacks looked at for one whose other library rows were silent too. */
        private const val COMEBACKS_CHECKED = 5

        /** Songs on Home's "Recently played" rail. */
        const val RECENT_LIMIT = 12

        /** How many of the newest listens "Recently played" looks through for its songs. */
        const val RECENT_WINDOW = 300

        /**
         * Cards [observeRecentPlays] reads by default: twice the rail's [RECENT_LIMIT], so the rail still fills
         * once library duplicates of one song are shown once (decided above the data layer).
         */
        const val RECENT_PLAY_CANDIDATES = 24

        /**
         * How many of the newest listens [observeRecentPlays] looks through. More than [RECENT_WINDOW]: a whole
         * playlist played through is one card, so the window must reach past it to the things heard before.
         */
        const val RECENT_PLAY_WINDOW = 1_000

        /** Library rows of one song looked up at once (far under SQLite's bind limit). */
        private const val MAX_BIND_IDS = 50
    }
}
