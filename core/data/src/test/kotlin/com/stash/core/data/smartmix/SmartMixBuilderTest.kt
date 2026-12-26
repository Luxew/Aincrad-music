package com.stash.core.data.smartmix

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.ArtistGenreEntity
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.genre.WeightedGenreCodec
import com.stash.core.data.prefs.MixLeaningPreference
import com.stash.core.data.prefs.RadioDepthPreference
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistFamilies
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.Freshness
import com.stash.core.data.recs.SongKey
import com.stash.core.model.MusicSource
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The kept mixes over a real library and a made-up source. The library: twelve shoegaze bands, six metal ones and four
 * nobody knows the genre of, six songs each, half of them on the phone. Each band has its own playlist, which keeps its songs
 * in the library and says nothing of who is near whom.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class SmartMixBuilderTest {

    private lateinit var db: StashDatabase
    private val families = mockk<ArtistFamilies>()
    private val freshness = mockk<Freshness>()
    private val limits = mockk<MixLimits>()
    private val leanings = mockk<MixLeaningPreference>()
    private val playable = mockk<PlayableNow>()
    private var heard: Map<String, Long> = emptyMap()
    private var barred = Barred.NOTHING
    private var leaning = MixLeaning.BALANCED

    private fun video(artist: String, title: String): String = "v" + Integer.toHexString("$artist|$title".hashCode()).padStart(10, '0')

    /** Puts ten new bands near everyone, and gives ten songs by any artist. */
    private val youtube = object : CandidateProvider {
        override val source = MixSource.YOUTUBE_MUSIC
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> =
            (1..10).map { RelatedArtist("New $it", 0.9 - it * 0.02) }
        override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> = emptyList()
        override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> =
            (1..10).map { FoundSong(artist.name, "Hit $it", videoId = video(artist.name, "Hit $it")) } +
                FoundSong("Someone else", "Cover of ${artist.name}", videoId = video("Someone else", artist.name))
        override suspend fun find(song: SeedSong): FoundSong? = null
    }

    private val down = object : CandidateProvider {
        override val source = MixSource.LISTENBRAINZ
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = throw IOException("down")
        override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> = throw IOException("down")
        override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = throw IOException("down")
        override suspend fun find(song: SeedSong): FoundSong? = throw IOException("down")
    }

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
        coEvery { families.within(any(), any()) } answers { ArtistFamily.byName(firstArg()) }
        coEvery { families.known(any()) } answers { ArtistFamily.byName(firstArg()) }
        coEvery { freshness.heard(any()) } answers { heard }
        coEvery { freshness.earlySkippedArtists(any()) } returns emptyMap()
        coEvery { limits.read() } answers { barred }
        coEvery { leanings.current(any()) } answers { leaning }
        coEvery { playable.onPhoneOnly() } returns false
        val bands = (1..12).map { "Gaze $it" to "shoegaze" } + (1..6).map { "Metal $it" to "thrash metal" } + (1..4).map { "Quiet $it" to null }
        bands.forEachIndexed { b, (name, genre) ->
            val playlist = db.playlistDao().insert(PlaylistEntity(name = name, source = MusicSource.LOCAL, sourceId = name))
            (1..6).forEach { n ->
                db.trackDao().insert(
                    TrackEntity(
                        id = b * 6L + n, title = "$name song $n", artist = name, album = "$name album ${(n + 1) / 2}",
                        canonicalArtist = name.lowercase(), canonicalTitle = "$name song $n".lowercase(),
                        youtubeId = video(name, "$n"), isDownloaded = n <= 3, isStreamable = true,
                    ),
                )
                db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlist, b * 6L + n))
            }
            if (genre != null) {
                val row = ArtistGenreEntity(name, WeightedGenreCodec.encode(listOf(WeightedGenre(genre, 1f))), ArtistGenreEntity.STATUS_TAGGED, 1L)
                db.artistGenreDao().upsertAll(listOf(row))
            }
        }
    }

    @After fun tearDown() = db.close()

    private fun id(artist: String, song: Int): Long {
        val (kind, n) = artist.split(" ").let { it[0] to it[1].toInt() }
        return (when (kind) { "Gaze" -> 0; "Metal" -> 12; else -> 18 } + n - 1) * 6L + song
    }

    /** Plays a song on this phone, [daysAgo] at noon. */
    private suspend fun play(artist: String, song: Int, times: Int, daysAgo: Int = 1) {
        val at = NOW - daysAgo * DAY
        repeat(times) { db.listeningEventDao().insert(ListeningEventEntity(trackId = id(artist, song), startedAt = at - it * 60_000L)) }
        db.openHelper.writableDatabase.execSQL(
            "UPDATE tracks SET play_count = play_count + $times, last_played = MAX(COALESCE(last_played, 0), $at) WHERE id = ${id(artist, song)}",
        )
    }

    private fun like(artist: String, song: Int) =
        db.openHelper.writableDatabase.execSQL("UPDATE tracks SET stash_liked_at = $NOW WHERE id = ${id(artist, song)}")

    private fun builder(vararg providers: CandidateProvider = arrayOf(youtube, down)): SmartMixBuilder {
        val library = MixLibrary(db.trackDao(), db.trackTagDao(), db.artistGenreDao(), db.listeningEventDao(), db.trackSkipEventDao(), db.recsHistoryDao())
            .also { it.now = { NOW } }
        val depth = object : RadioDepthPreference {
            override suspend fun depth() = RadioDepth.MIXED
            override suspend fun setDepth(depth: RadioDepth) = Unit
        }
        val radio = SmartRadioEngine(library, providers.toSet(), families, freshness, limits, depth, playable)
            .also { it.now = { NOW }; it.today = { TODAY } }
        return SmartMixBuilder(library, radio, db.recsHistoryDao(), freshness, limits, leanings, providers.toSet())
            .also { it.now = { NOW }; it.zone = { ZoneOffset.UTC } }
    }

    private val BuiltMix.artists get() = chosen.map { it.song.artist }
    private val BuiltMix.words get() = chosen.map { it.songKey }
    private val MixCandidate.row get() = song.track!!

    /** A week of shoegaze: three bands, twelve plays. */
    private suspend fun week(daysAgo: Int = 1) {
        play("Gaze 1", 1, 5, daysAgo); play("Gaze 2", 1, 4, daysAgo); play("Gaze 3", 1, 3, daysAgo)
    }

    // -- My Taste ------------------------------------------------------------------------------------------------------

    @Test fun `My Taste is what the listener likes and plays most, and nothing new`() = runTest {
        like("Metal 1", 5); like("Quiet 1", 2)
        for (n in 1..8) play("Gaze $n", 1, 3 + n, daysAgo = 200) // long ago counts too
        play("Gaze 12", 1, 1)
        val mix = builder().make(MixKey(MixKind.MY_TASTE), 1L, onPhone = false)!!
        assertThat(mix.chosen.all { it.inLibrary }).isTrue()
        val ids = mix.chosen.map { it.row.id }
        assertThat(ids).containsAtLeastElementsIn(listOf(id("Metal 1", 5), id("Quiet 1", 2)) + (1..8).map { id("Gaze $it", 1) })
        assertThat(mix.artists.toSet() - (1..8).map { "Gaze $it" }.toSet()).containsAnyIn(listOf("Metal 1", "Quiet 1"))
        assertThat(mix.artists).containsNoneIn((9..11).map { "Gaze $it" }) // never played, never liked
        assertThat(mix.chosen.first { it.row.id == id("Metal 1", 5) }.reason).isEqualTo(MixReason.Liked)
        assertThat(mix.chosen.first { it.row.id == id("Gaze 8", 1) }.reason).isEqualTo(MixReason.PlayedOften(11))
        // Which of their other songs come in is up to the dice.
        assertThat(mix.chosen.first { it.song.artist == "Gaze 8" && it.row.id != id("Gaze 8", 1) }.reason).isEqualTo(MixReason.Favourite("Gaze 8"))
    }

    @Test fun `the same dice make the same mix, others another`() = runTest {
        for (n in 1..12) for (s in 1..4) play("Gaze $n", s, 3)
        val a = builder().make(MixKey(MixKind.MY_TASTE), 1L, onPhone = false)!!.words
        assertThat(a).hasSize(SmartMixBuilder.SIZE)
        assertThat(builder().make(MixKey(MixKind.MY_TASTE), 1L, onPhone = false)!!.words).isEqualTo(a)
        assertThat(builder().make(MixKey(MixKind.MY_TASTE), 2L, onPhone = false)!!.words).isNotEqualTo(a)
    }

    // -- Weekly Mix ----------------------------------------------------------------------------------------------------

    @Test fun `Weekly Mix is made from the last seven days, and says so`() = runTest {
        week()
        play("Metal 1", 1, 9, daysAgo = 8) // a week and a day ago
        heard = listOf("Gaze 1", "Gaze 2", "Gaze 3").associate { SongKey.of(it, "$it song 1") to NOW - DAY }
        val mix = builder().make(MixKey(MixKind.WEEKLY), 1L, onPhone = false)!!
        assertThat(mix.params.from).isEqualTo("2026-12-19")
        assertThat(mix.params.to).isEqualTo("2026-12-25")
        assertThat(mix.params.seeds).containsExactly("Gaze 1", "Gaze 2", "Gaze 3").inOrder()
        assertThat(mix.chosen).hasSize(SmartMixBuilder.SIZE)
        assertThat(mix.artists.none { it.startsWith("Metal") || it.startsWith("Quiet") }).isTrue()
        // What was played plays again, and there is more than that: the listener's own and new.
        assertThat(mix.words).containsAtLeastElementsIn(heard.keys)
        assertThat(mix.artists.any { it.startsWith("New") }).isTrue()
        assertThat(mix.chosen.any { it.inLibrary && it.song.artist !in mix.params.seeds }).isTrue()
        assertThat(mix.words).containsNoDuplicates()
    }

    @Test fun `in a quiet week it looks further back, and with nothing played there is none`() = runTest {
        assertThat(builder().make(MixKey(MixKind.WEEKLY), 1L, onPhone = false)).isNull()
        week(daysAgo = 10)
        play("Gaze 5", 1, 2)
        assertThat(builder().make(MixKey(MixKind.WEEKLY), 1L, onPhone = false)!!.params.from).isEqualTo("2026-12-12")
    }

    @Test fun `what another phone played is not this one's week`() = runTest {
        week()
        db.openHelper.writableDatabase.execSQL("UPDATE listening_events SET origin_device = 'tablet'")
        assertThat(builder().make(MixKey(MixKind.WEEKLY), 1L, onPhone = false)).isNull()
    }

    // -- Discover Mix --------------------------------------------------------------------------------------------------

    @Test fun `Discover Mix plays nothing the listener knows well`() = runTest {
        for (n in 1..6) for (s in 1..3) play("Gaze $n", s, 4)
        val mix = builder().make(MixKey(MixKind.DISCOVER), 1L, onPhone = false)!!
        assertThat(mix.chosen).hasSize(SmartMixBuilder.SIZE)
        assertThat(mix.chosen.filter { it.inLibrary }.all { it.row.playCount <= 1 }).isTrue()
        assertThat(mix.chosen.count { !it.inLibrary }).isAtLeast(20)
        assertThat(mix.artists.none { it.startsWith("Metal") }).isTrue()
        assertThat(mix.params.seeds).hasSize(6)
        assertThat(mix.params.from).isNull()
    }

    @Test fun `without a play or a like there is nothing to discover from`() = runTest {
        assertThat(builder().make(MixKey(MixKind.DISCOVER), 1L, onPhone = false)).isNull()
    }

    // -- Genre Mix -----------------------------------------------------------------------------------------------------

    @Test fun `Genre Mix plays one genre, by what is known and not by names`() = runTest {
        play("Gaze 1", 1, 5); play("Quiet 1", 1, 5)
        val mix = builder().make(MixKey(MixKind.GENRE, "shoegaze"), 1L, onPhone = false)!!
        assertThat(mix.chosen).hasSize(SmartMixBuilder.SIZE)
        assertThat(mix.artists.all { it.startsWith("Gaze") }).isTrue()
        assertThat(mix.chosen.count { !it.inLibrary }).isIn(5..15)
        assertThat(mix.chosen.map { it.reason }.toSet()).containsExactly(MixReason.SameGenre("shoegaze"))
        mix.artists.windowed(4).forEach { assertThat(it).containsNoDuplicates() }
        assertThat(mix.spare.map { it.songKey }).containsNoneIn(mix.words)
        assertThat(builder().make(MixKey(MixKind.GENRE, "polka"), 1L, onPhone = false)).isNull()
    }

    @Test fun `the genres with a mix are the ones played, each with enough to play`() = runTest {
        assertThat(builder().genres(onPhone = false)).isEmpty()
        play("Gaze 1", 1, 5); play("Metal 1", 1, 2); play("Quiet 1", 1, 9)
        assertThat(builder().genres(onPhone = false)).containsExactly("shoegaze", "thrash metal").inOrder()
        // On the phone, metal is six bands with three songs each: still enough.
        assertThat(builder().genres(onPhone = true)).containsExactly("shoegaze", "thrash metal").inOrder()
        db.openHelper.writableDatabase.execSQL("DELETE FROM tracks WHERE artist IN ('Metal 4', 'Metal 5', 'Metal 6')")
        assertThat(builder().genres(onPhone = false)).containsExactly("shoegaze")
    }

    // -- All of them ---------------------------------------------------------------------------------------------------

    @Test fun `with every source down, or on the phone only, each still comes out`() = runTest {
        week()
        for (n in 1..12) play("Gaze $n", 1, 3, daysAgo = 2)
        val keys = listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.DISCOVER), MixKey(MixKind.MY_TASTE), MixKey(MixKind.GENRE, "shoegaze"))
        for (key in keys) {
            val alone = builder(down).make(key, 1L, onPhone = false)
            assertThat(alone?.chosen.orEmpty().size).isAtLeast(SmartMixBuilder.MIN_SONGS)
            assertThat(alone!!.chosen.all { it.inLibrary }).isTrue()
            val phone = builder().make(key, 1L, onPhone = true)
            assertThat(phone?.chosen.orEmpty().size).isAtLeast(SmartMixBuilder.MIN_SONGS)
            assertThat(phone!!.chosen.all { it.row.isDownloaded }).isTrue()
            assertThat(phone.params.onPhone).isTrue()
        }
    }

    @Test fun `what was blocked is in none`() = runTest {
        week()
        for (n in 1..12) play("Gaze $n", 1, 3, daysAgo = 2)
        val out = SongKey.of("Gaze 1", "Gaze 1 song 1")
        barred = Barred(setOf(out), setOf(video("Gaze 2", "1")))
        val keys = listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.DISCOVER), MixKey(MixKind.MY_TASTE), MixKey(MixKind.GENRE, "shoegaze"))
        for (key in keys) {
            val mix = builder().make(key, 1L, onPhone = false)!!
            assertThat(mix.words).doesNotContain(out)
            assertThat(mix.chosen.map { it.song.videoId }).doesNotContain(video("Gaze 2", "1"))
        }
    }

    @Test fun `an artist not to recommend is in none, nor is a mix made from them`() = runTest {
        week()
        for (n in 1..12) play("Gaze $n", 1, 3, daysAgo = 2)
        barred = Barred(emptySet(), emptySet(), artists = setOf(ArtistKey.of("Gaze 1")))
        val keys = listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.DISCOVER), MixKey(MixKind.MY_TASTE), MixKey(MixKind.GENRE, "shoegaze"))
        for (key in keys) {
            val mix = builder().make(key, 1L, onPhone = false)!!
            assertThat(mix.artists).doesNotContain("Gaze 1")
            assertThat(mix.params.seeds).doesNotContain("Gaze 1")
        }
    }

    @Test fun `a genre the listener wants less of loses its mix`() = runTest {
        play("Gaze 1", 1, 5); play("Metal 1", 1, 2)
        barred = Barred(emptySet(), emptySet(), lessGenres = setOf("shoegaze"))
        assertThat(builder().genres(onPhone = false)).containsExactly("thrash metal")
    }

    @Test fun `familiar plays more of the listener's own than varied, and says which it was`() = runTest {
        week()
        for (n in 1..12) play("Gaze $n", 1, 3, daysAgo = 2)
        for (key in listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.DISCOVER), MixKey(MixKind.GENRE, "shoegaze"))) {
            leaning = MixLeaning.FAMILIAR
            val near = builder().make(key, 1L, onPhone = false)!!
            leaning = MixLeaning.VARIED
            val far = builder().make(key, 1L, onPhone = false)!!
            assertThat(near.chosen.count { it.inLibrary }).isGreaterThan(far.chosen.count { it.inLibrary })
            assertThat(near.params.leaning to far.params.leaning).isEqualTo(MixLeaning.FAMILIAR to MixLeaning.VARIED)
        }
    }

    @Test fun `on the phone only, what the sources have is shown apart`() = runTest {
        week()
        for (key in listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.GENRE, "shoegaze"))) {
            val mix = builder().make(key, 1L, onPhone = true)!!
            assertThat(mix.chosen.all { it.row.isDownloaded }).isTrue()
            assertThat(mix.suggested).isNotEmpty()
            assertThat(mix.suggested.none { it.inLibrary }).isTrue()
        }
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        val TODAY: LocalDate = LocalDate.of(2026, 12, 25)
        val NOW: Long = TODAY.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}
