package com.stash.core.data.listening

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.db.entity.TrackSkipEventEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import kotlin.random.Random

/**
 * Every figure of Your listening and the recap against the events it is made from (docs/HISTORIAL_LOCAL.md): the same
 * figure is worked out here from the plain list of listens, with none of the app's SQL, and both must agree — for
 * several periods, after deleting a listen, a day, a period and everything, and once the app has been closed and opened
 * again.
 *
 * The history is made up but fixed (one seed): four months of songs that share artists and albums, some of them spelled
 * with other capitals; listens with no real time measured, others from before the local day was stored, and others from
 * another device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class HistoryFiguresMatchEventsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val zone: ZoneId = ZoneId.of("America/Lima")
    private lateinit var db: StashDatabase
    private lateinit var history: ListeningHistoryRepository

    private data class Song(val id: Long, val artist: String, val album: String, val albumArtist: String, val durationMs: Long)

    /** A listen as it was stored. */
    private data class Listen(
        val id: Long,
        val song: Song,
        val startedAt: Long,
        val localDay: Long?,
        val localMinute: Int?,
        val listenedMs: Long?,
        val origin: String?,
    ) {
        /** The listener's day; one with no day stored counts on its UTC day. */
        val day: Long get() = localDay ?: (startedAt / DAY_MS)
        val hour: Int get() = (localMinute?.toLong() ?: (startedAt % DAY_MS / 60_000)).toInt() / 60

        /** The time it counts for: the real one, or the song's length when it isn't known. */
        val ms: Long get() = listenedMs ?: song.durationMs
    }

    private val songs = listOf(
        Song(1, "Daft Punk", "Discovery", "Daft Punk", 224_000),
        Song(2, "daft punk", "discovery", "", 320_000),
        Song(3, "Daft Punk", "Homework", "Daft Punk", 429_000),
        Song(4, "Radiohead", "In Rainbows", "Radiohead", 237_000),
        Song(5, "Radiohead", "In Rainbows", "Radiohead", 255_000),
        Song(6, "Nujabes", "Modal Soul", "", 290_000),
        Song(7, "Nujabes", "", "", 180_000), // a single with no album
        Song(8, "Tame Impala", "Currents", "Tame Impala", 467_000),
        Song(9, "TAME IMPALA", "The Slow Rush", "Tame Impala", 215_000),
        Song(10, "Yuki Kajiura", "Aincrad", "Various Artists", 150_000),
        Song(11, "LiSA", "Aincrad", "Various Artists", 0), // no length known
        Song(12, "Bad Bunny", "Un Verano Sin Ti", "Bad Bunny", 178_000),
    )

    @Before fun setUp() {
        context.deleteDatabase(DB)
        open()
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(DB)
    }

    private fun open() {
        db = Room.databaseBuilder(context, StashDatabase::class.java, DB).allowMainThreadQueries().build()
        history = ListeningHistoryRepository(db.listeningHistoryDao(), { 0L }, { zone })
    }

    private suspend fun fill(): MutableList<Listen> {
        for (s in songs) {
            db.trackDao().insert(
                TrackEntity(
                    id = s.id, title = "Song ${s.id}", artist = s.artist, album = s.album, albumArtist = s.albumArtist,
                    durationMs = s.durationMs, canonicalTitle = "song ${s.id}", canonicalArtist = s.artist.lowercase(),
                ),
            )
        }
        val random = Random(20261225)
        val listens = ArrayList<Listen>()
        repeat(500) { i ->
            // Some songs come back far more than others, as in a real history.
            val song = songs[minOf(random.nextInt(songs.size), random.nextInt(songs.size))]
            val day = FIRST_DAY + random.nextInt(DAYS)
            val minute = random.nextInt(24 * 60)
            val startedAt = ListeningDay.startOf(day, zone) + minute * 60_000L + i // no two alike
            val stamped = random.nextInt(20) != 0
            val listenedMs = if (random.nextInt(4) == 0) null else 30_000L + random.nextInt(200_000)
            val origin = if (random.nextInt(10) == 0) "d_web00000000000" else null
            val id = db.listeningEventDao().insert(
                ListeningEventEntity(
                    trackId = song.id, startedAt = startedAt, completedAt = if (origin == null) startedAt + 90_000 else null,
                    originDevice = origin, localDay = day.takeIf { stamped }, localMinute = minute.takeIf { stamped }, listenedMs = listenedMs,
                ),
            )
            listens += Listen(id, song, startedAt, day.takeIf { stamped }, minute.takeIf { stamped }, listenedMs, origin)
        }
        repeat(60) {
            val at = ListeningDay.startOf(FIRST_DAY + random.nextInt(DAYS), zone) + random.nextInt(86_000_000)
            db.trackSkipEventDao().insert(TrackSkipEventEntity(trackId = songs.random(random).id, skippedAt = at, positionMs = 4_000))
        }
        db.listeningEventDao().backfillMissingTrackStats()
        return listens
    }

    private val periods = listOf(
        "the whole history" to DayRange(0, 100_000),
        "a week" to DayRange(FIRST_DAY + 40, FIRST_DAY + 46),
        "a month" to DayRange(FIRST_DAY + 30, FIRST_DAY + 59),
        "one day" to DayRange(FIRST_DAY + 50, FIRST_DAY + 50),
        "before anything was heard" to DayRange(0, FIRST_DAY - 10),
    )

    /** Every figure of every period, from the app and from [listens]. */
    private suspend fun assertFiguresMatch(listens: List<Listen>, whenIs: String) {
        for ((name, range) in periods) {
            val at = "$whenIs, $name"
            val inRange = listens.filter { it.day in range }

            val totals = history.observeTotals(range).first()
            assertEquals("$at: listens", inRange.size, totals.plays)
            assertEquals("$at: songs", inRange.distinctBy { it.song.id }.size, totals.songs)
            assertEquals("$at: artists", inRange.distinctBy { it.song.artist.lowercase() }.size, totals.artists)
            assertEquals("$at: days", inRange.distinctBy { it.day }.size, totals.days)
            assertEquals("$at: time", inRange.sumOf { it.ms }, totals.listenedMs)
            assertEquals("$at: listens with no time measured", inRange.count { it.listenedMs == null }, totals.estimatedPlays)

            assertEquals(
                "$at: per day",
                inRange.groupBy { it.day }.toSortedMap().map { (day, l) -> Triple(day, l.size, l.sumOf { it.ms }) },
                history.observeDayCounts(range).first().map { Triple(it.day, it.plays, it.listenedMs) },
            )
            assertEquals(
                "$at: per hour",
                inRange.groupingBy { it.hour }.eachCount().toSortedMap().toList(),
                history.observeHourHistogram(range).first().map { it.hour to it.plays },
            )
            assertEquals(
                "$at: top songs",
                inRange.groupBy { it.song.id }.map { (id, l) -> Top("$id", l) }.sortedWith(topOrder.thenBy { it.key.toLong() }),
                history.observeTopTracks(range, 100).first().map { Top("${it.track.id}", it.plays, 1, it.lastPlayedAt, it.listenedMs) },
            )
            assertEquals(
                "$at: top artists",
                inRange.groupBy { it.song.artist.lowercase() }.map { (artist, l) -> Top(artist, l) }.sortedWith(topOrder.thenBy { it.key }),
                history.observeTopArtists(range, 100).first()
                    .map { Top(it.artist.lowercase(), it.plays, it.songs, it.lastPlayedAt, it.listenedMs) },
            )
            assertEquals(
                "$at: top albums",
                inRange.filter { it.song.album.isNotEmpty() }
                    .groupBy { "${it.song.album} by ${it.song.albumArtist.ifEmpty { it.song.artist }}".lowercase() }
                    .map { (album, l) -> Top(album, l) }.sortedWith(topOrder),
                history.observeTopAlbums(range, 100).first()
                    .map { Top("${it.album} by ${it.artist}".lowercase(), it.plays, it.songs, it.lastPlayedAt, it.listenedMs) },
            )
            val heardBefore = listens.filter { it.day < range.fromDay }.map { it.song.id }.toSet()
            assertEquals("$at: new songs", inRange.map { it.song.id }.toSet().minus(heardBefore).size, history.countNewTracksIn(range))
            assertEquals(
                "$at: the most of one song in a day",
                inRange.groupBy { it.day to it.song.id }.map { (key, l) -> Triple(key.first, key.second, l.size) }
                    .sortedWith(compareByDescending<Triple<Long, Long, Int>> { it.third }.thenByDescending { it.first }.thenBy { it.second })
                    .firstOrNull(),
                history.obsession(range)?.let { Triple(it.day, it.track.id, it.plays) },
            )
        }
        assertEquals("$whenIs: first day", listens.minOfOrNull { it.day }, history.firstListenDay())
        // The Library's play counts, and so the mixes, are this phone's listens only.
        val own = listens.filter { it.origin == null }.groupBy { it.song.id }
        for (s in songs) {
            val row = db.trackDao().getById(s.id)!!
            assertEquals("$whenIs: play count of song ${s.id}", own[s.id].orEmpty().size, row.playCount)
            assertEquals("$whenIs: last played of song ${s.id}", own[s.id]?.maxOf { it.startedAt + 90_000 }, row.lastPlayed?.toEpochMilli())
        }
    }

    /** One line of a top list, by the fields that say what it counts. */
    private data class Top(val key: String, val plays: Int, val songs: Int, val lastAt: Long, val ms: Long) {
        constructor(key: String, listens: List<Listen>) :
            this(key, listens.size, listens.distinctBy { it.song.id }.size, listens.maxOf { it.startedAt }, listens.sumOf { it.ms })
    }

    private val topOrder = compareByDescending<Top> { it.plays }.thenByDescending { it.lastAt }

    @Test fun `every figure is the events, before and after deleting, and once the app is opened again`() = runTest {
        val listens = fill()
        assertFiguresMatch(listens, "as heard")

        db.close()
        open()
        assertFiguresMatch(listens, "after a restart")

        val one = listens.first { it.day in periods[1].second }
        assertEquals(1, history.deleteListen(one.id))
        listens -= one
        assertFiguresMatch(listens, "with one listen deleted")

        val day = FIRST_DAY + 50
        assertEquals(listens.count { it.day == day }, history.deleteDay(day))
        listens.removeAll { it.day == day }
        assertFiguresMatch(listens, "with one day deleted")

        val period = DayRange(FIRST_DAY + 35, FIRST_DAY + 70)
        val going = listens.count { it.day in period }
        assertTrue("the period has listens to delete", going > 50)
        assertEquals(going, history.deleteRange(period))
        listens.removeAll { it.day in period }
        assertFiguresMatch(listens, "with a period deleted")

        db.close()
        open()
        assertFiguresMatch(listens, "after another restart")

        assertEquals(listens.size, history.deleteAll())
        listens.clear()
        assertFiguresMatch(listens, "with everything deleted")
        // Nothing is left for a mix to be made from either.
        assertEquals(emptyList<Any>(), db.listeningEventDao().getTopArtistsSince(0, 10))
        assertEquals(0, songs.sumOf { db.trackSkipEventDao().countSkipsSince(it.id, 0) })
    }

    private companion object {
        const val DB = "history-figures-test"
        const val DAY_MS = 86_400_000L

        /** 26 August 2026. */
        const val FIRST_DAY = 20_691L
        const val DAYS = 120
    }
}
