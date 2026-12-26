package com.stash.core.data.smartmix

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.dao.MixTasteDao
import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.db.entity.ArtistGenreEntity
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.genre.WeightedGenreCodec
import com.stash.core.data.prefs.RadioDepthPreference
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistFamilies
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.Freshness
import com.stash.core.data.recs.SongKey
import com.stash.core.data.smartmix.MixTaste.Companion.toRow
import com.stash.core.model.MusicSource
import com.stash.core.model.Track
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

/**
 * Artist Radio and Track Radio over a real library and made-up sources. The library: Slowdive with six songs, and thirty
 * shoegaze bands with four songs each, half of them on the phone; YouTube Music knows the first twenty and forty more.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class SmartRadioEngineTest {

    private lateinit var db: StashDatabase
    private val families = mockk<ArtistFamilies>()
    private val freshness = mockk<Freshness>()
    private val skips = mockk<TrackSkipEventDao>()
    private val blocklist = mockk<TrackBlocklistDao>()
    private val tasteRows = mockk<MixTasteDao>()
    private var tastes: List<MixTaste> = emptyList()
    private val playable = mockk<PlayableNow>()

    private var depth = RadioDepth.MIXED
    private var onPhone = false
    private var heard: Map<String, Long> = emptyMap()
    private var skipped: Map<String, Int> = emptyMap()
    private var asked = 0

    private val aliases = listOf("Mojave 3", "Neil Halstead")
    private val slowdive = ArtistFamily(
        ArtistKey.of("Slowdive"), (listOf("Slowdive") + aliases).flatMap { ArtistKey.creditKeys(it) }.toSet(), fromMusicBrainz = true,
    )

    private fun video(artist: String, title: String): String = "v" + Integer.toHexString("$artist|$title".hashCode()).padStart(10, '0')

    /** A source that knows twenty of the library's bands, forty it doesn't have, and ten songs by each. */
    private val youtube = object : CandidateProvider {
        override val source = MixSource.YOUTUBE_MUSIC
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> {
            asked++
            if (seed.name != "Slowdive") return emptyList()
            return (aliases + (1..20).flatMap { listOf("Band $it", "New ${2 * it - 1}", "New ${2 * it}") })
                .mapIndexed { i, n -> RelatedArtist(n, (0.9 - i * 0.01).coerceAtLeast(0.3)) }
        }

        override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> =
            if (seed.artist != "Slowdive") emptyList()
            else (1..15).map { FoundSong("Near $it", "Near song $it", videoId = video("Near $it", "Near song $it"), closeness = 0.8) }

        override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> =
            (1..10).map { FoundSong(artist.name, "Hit $it", videoId = video(artist.name, "Hit $it")) }

        override suspend fun find(song: SeedSong) = FoundSong(song.artist, song.title, videoId = video(song.artist, song.title))
    }

    private val down = object : CandidateProvider {
        override val source = MixSource.LISTENBRAINZ
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = throw IOException("down")
        override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> = throw IOException("down")
        override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = throw IOException("down")
        override suspend fun find(song: SeedSong): FoundSong? = throw IOException("down")
    }

    /** A source that never answers. */
    private val stuck = object : CandidateProvider {
        override val source = MixSource.YOUTUBE_MUSIC
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = awaitCancellation()
        override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> = awaitCancellation()
        override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = awaitCancellation()
        override suspend fun find(song: SeedSong): FoundSong? = awaitCancellation()
    }

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
        var id = 0L
        val rows = (1..6).map { TrackEntity(id = ++id, title = "Slowdive song $it", artist = "Slowdive", youtubeId = video("Slowdive", "Slowdive song $it"), isDownloaded = it <= 3, isStreamable = true) } +
            (1..30).flatMap { band ->
                (1..4).map { TrackEntity(id = ++id, title = "Band $band song $it", artist = "Band $band", album = "Album $it", youtubeId = video("Band $band", "$it"), isDownloaded = it <= 2, isStreamable = true) }
            }
        rows.forEach { db.trackDao().insert(it) }
        val playlist = db.playlistDao().insert(PlaylistEntity(name = "All", source = MusicSource.LOCAL))
        db.playlistDao().insertAllCrossRefs(rows.map { PlaylistTrackCrossRef(playlist, it.id) })
        // More songs than a playlist may have to say who is near: only the genres and the sources do.
        val filler = (1..100).map { TrackEntity(id = ++id, title = "Other $it", artist = "Metal band ${it % 9}", isDownloaded = true) }
        filler.forEach { db.trackDao().insert(it) }
        db.playlistDao().insertAllCrossRefs(filler.map { PlaylistTrackCrossRef(playlist, it.id) })
        db.artistGenreDao().upsertAll(
            (listOf("Slowdive") + (1..30).map { "Band $it" }).map { tagged(it, "shoegaze") } + (0..8).map { tagged("Metal band $it", "thrash metal") },
        )
        coEvery { families.within(any(), any()) } answers { familyOf(firstArg()) }
        coEvery { families.known(any()) } answers { familyOf(firstArg()) }
        coEvery { freshness.heard(any()) } answers { heard }
        coEvery { freshness.earlySkippedArtists(any()) } answers { skipped }
        coEvery { skips.getEarlySkipBannedCanonicalKeys(any(), any(), any()) } returns emptyList()
        coEvery { blocklist.getAllKeys() } returns emptyList()
        coEvery { blocklist.getAllYoutubeIds() } returns emptyList()
        coEvery { tasteRows.all() } answers { tastes.map { it.toRow(1L) } }
        coEvery { playable.onPhoneOnly() } answers { onPhone }
    }

    @After fun tearDown() = db.close()

    private fun tagged(artist: String, genre: String) =
        ArtistGenreEntity(artist, WeightedGenreCodec.encode(listOf(WeightedGenre(genre, 1f))), ArtistGenreEntity.STATUS_TAGGED, 1L)

    private fun familyOf(name: String) = if (name in slowdive) slowdive else ArtistFamily.byName(name)

    private fun engine(vararg providers: CandidateProvider = arrayOf(youtube, down), day: LocalDate = LocalDate.of(2026, 12, 25)): SmartRadioEngine {
        val library = MixLibrary(db.trackDao(), db.trackTagDao(), db.artistGenreDao(), db.listeningEventDao(), db.trackSkipEventDao(), db.recsHistoryDao())
        val depthPreference = object : RadioDepthPreference {
            override suspend fun depth() = depth
            override suspend fun setDepth(depth: RadioDepth) { this@SmartRadioEngineTest.depth = depth }
        }
        return SmartRadioEngine(library, providers.toSet(), families, freshness, MixLimits(skips, blocklist, tasteRows), depthPreference, playable).also { it.today = { day } }
    }

    private suspend fun SmartRadioEngine.first(count: Int, seed: RadioSeed): List<Track> {
        val (station, songs) = start(seed)
        val all = songs.toMutableList()
        while (all.size < count) all += station.nextBatch().ifEmpty { break }
        return all.take(count)
    }

    private val artist = RadioSeed.Artist("Slowdive")
    private val song = RadioSeed.Song("Slowdive song 2", "Slowdive")
    private val Track.key get() = SongKey.of(this.artist, title)
    private val Track.isOwn get() = id in 1..1_000

    @Test fun `Artist Radio opens with the artist and goes on with the ones near`() = runTest {
        val songs = engine().first(36, artist)
        assertThat(songs).hasSize(36)
        assertThat(songs.first().artist).isEqualTo("Slowdive")
        assertThat(songs.take(12).count { it.artist == "Slowdive" }).isEqualTo(2)
        assertThat(songs.take(12).map { it.artist }.toSet().size).isAtLeast(9)
        assertThat(songs.map { it.key }).containsNoDuplicates()
        assertThat(songs.none { it.artist.startsWith("Metal") || it.artist in aliases }).isTrue()
        songs.windowed(8).forEach { w -> assertThat(w.map { it.artist }.filter { it != "Slowdive" }).containsNoDuplicates() }
        assertThat(songs.any { it.isOwn && it.artist != "Slowdive" }).isTrue()
        assertThat(songs.any { !it.isOwn && it.youtubeId != null && it.isStreamable }).isTrue()
    }

    @Test fun `Track Radio opens with the song itself, the listener's own copy`() = runTest {
        val songs = engine().first(24, song)
        assertThat(songs.first().id).isEqualTo(2)
        assertThat(songs.map { it.key }).containsNoDuplicates()
        assertThat(songs.any { it.artist.startsWith("Near ") }).isTrue()
    }

    @Test fun `a song that isn't in the library is found, with or without its video`() = runTest {
        val withVideo = engine().first(12, RadioSeed.Song("Alison", "Slowdive", "aaaaaaaaaaa"))
        assertThat(withVideo.first().youtubeId).isEqualTo("aaaaaaaaaaa")
        val without = engine().first(12, RadioSeed.Song("Alison", "Slowdive"))
        assertThat(without.first().title).isEqualTo("Alison")
        assertThat(without.first().youtubeId).isEqualTo(video("Slowdive", "Alison"))
    }

    @Test fun `the same station opens the same all day and differently tomorrow`() = runTest {
        val a = engine().first(24, artist).map { it.key }
        assertThat(engine().first(24, artist).map { it.key }).isEqualTo(a)
        assertThat(engine(day = LocalDate.of(2026, 12, 26)).first(24, artist).map { it.key }).isNotEqualTo(a)
    }

    @Test fun `with every source down the library alone still makes both radios`() = runTest {
        for (seed in listOf(artist, song)) {
            val songs = engine(down).first(24, seed)
            assertThat(songs).hasSize(24)
            assertThat(songs.all { it.isOwn }).isTrue()
            assertThat(songs.none { it.artist.startsWith("Metal") }).isTrue()
            assertThat(songs.map { it.key }).containsNoDuplicates()
        }
    }

    @Test fun `a source that never answers doesn't hold the station up`() = runTest {
        val songs = engine(stuck).first(12, artist)
        assertThat(songs).hasSize(12)
        assertThat(currentTime).isLessThan(20_000)
    }

    @Test fun `when nothing may stream only what is on the phone plays`() = runTest {
        onPhone = true
        val songs = engine().first(36, artist)
        assertThat(songs).hasSize(36)
        assertThat(songs.all { it.isDownloaded }).isTrue()
        onPhone = false
        val (_, started) = engine().startOnPhone(artist)
        assertThat(started).hasSize(12)
        assertThat(started.all { it.isDownloaded }).isTrue()
    }

    @Test fun `the connection going while it plays leaves the station with what is on the phone`() = runTest {
        val (station, opening) = engine().start(artist)
        assertThat(opening.any { !it.isDownloaded }).isTrue()
        onPhone = true
        val later = station.nextBatch()
        assertThat(later).isNotEmpty()
        assertThat(later.all { it.isDownloaded }).isTrue()
    }

    @Test fun `the listener's own songs lead close by and give way far out`() = runTest {
        suspend fun own(at: RadioDepth): Int {
            depth = at
            return engine().first(36, artist).count { it.isOwn && it.artist != "Slowdive" }
        }
        val close = own(RadioDepth.CLOSE)
        val far = own(RadioDepth.FAR)
        assertThat(close).isGreaterThan(far)
        assertThat(far).isAtLeast(3)
    }

    @Test fun `songs heard lately are left out while there are others, and then the oldest come back`() = runTest {
        val opening = engine().first(24, artist)
        heard = opening.associate { it.key to 1L }
        assertThat(engine().first(24, artist).map { it.key }.toSet().intersect(heard.keys)).isEmpty()

        onPhone = true
        heard = db.trackDao().getAllDownloaded().associate { SongKey.of(it.artist, it.title) to it.id }
        val again = engine().first(12, artist)
        assertThat(again).hasSize(12)
        assertThat(again.maxOf { it.id }).isLessThan(60)
    }

    @Test fun `blocked and banned songs never play`() = runTest {
        val opening = engine().first(24, artist)
        val blocked = opening[1]
        val banned = opening[2]
        coEvery { blocklist.getAllYoutubeIds() } returns listOf(blocked.youtubeId!!)
        coEvery { skips.getEarlySkipBannedCanonicalKeys(any(), any(), any()) } returns listOf(banned.key)
        val after = engine().first(36, artist).map { it.key }
        assertThat(after).containsNoneOf(blocked.key, banned.key)
    }

    @Test fun `an artist not to recommend leaves the station at once, and still plays when it starts from them`() = runTest {
        val (station, opening) = engine().start(artist)
        val victim = opening.first { it.artist != "Slowdive" }.artist
        tastes = listOf(MixTaste.NotArtist(victim))
        val later = station.nextBatch() + station.nextBatch() + station.nextBatch()
        assertThat(later.map { it.artist }).doesNotContain(victim)
        assertThat(engine().first(24, artist).map { it.artist }).doesNotContain(victim)
        tastes = listOf(MixTaste.NotArtist("Slowdive"))
        assertThat(engine().first(24, artist).count { it.artist == "Slowdive" }).isAtLeast(2)
    }

    @Test fun `a song said no to doesn't play, whoever starts the station`() = runTest {
        tastes = listOf(MixTaste.NotSong("Slowdive song 1", "Slowdive"))
        assertThat(engine().first(48, artist).map { it.title }).doesNotContain("Slowdive song 1")
    }

    @Test fun `less of an artist is less of them`() = runTest {
        suspend fun turns(): Map<String, Int> =
            (1..12).flatMap { d -> engine(day = LocalDate.of(2026, 12, d)).first(24, artist) }.groupingBy { it.artist }.eachCount()
        // Whoever plays most besides the seed. (Not the nearest one: a Mixed radio starts past the first three.)
        val (most, times) = (turns() - "Slowdive").maxBy { it.value }.toPair()
        assertThat(times).isAtLeast(4)
        tastes = listOf(MixTaste.LessArtist(most))
        assertThat(turns()[most] ?: 0).isLessThan(times)
    }

    @Test fun `a mix says what its sources named that can't play here`() = runTest {
        // No one has songs by the bands it doesn't have, and ListenBrainz names some.
        val without = object : CandidateProvider by youtube {
            override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> =
                youtube.relatedArtists(seed, depth).map { if (it.name.startsWith("New")) it.copy(mbid = "id of " + it.name) else it }
            override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = if (artist.name.startsWith("New")) emptyList() else youtube.songsBy(artist)
        }
        val names = object : CandidateProvider by down {
            override suspend fun namedSongsBy(artist: RelatedArtist): List<FoundSong> =
                if (artist.mbid == null) emptyList() else (1..4).map { FoundSong(artist.name, "Named $it") }
        }
        val mix = engine(without, names).mix(artist, RadioDepth.MIXED, onPhone = false, size = 24, spare = 5, ideas = 6, rules = StationRules())
        assertThat(mix.chosen).hasSize(24)
        assertThat(mix.chosen.none { it.song.artist.startsWith("New") }).isTrue()
        assertThat(mix.suggested).hasSize(6)
        assertThat(mix.suggested.all { it.song.artist.startsWith("New") && it.song.title.startsWith("Named") }).isTrue()
        assertThat(mix.suggested.map { it.artistKey }).containsNoDuplicates()
        // With the phone's songs alone, what YouTube Music has is an idea too.
        val phone = engine().mix(artist, RadioDepth.MIXED, onPhone = true, size = 24, spare = 5, ideas = 6, rules = StationRules())
        assertThat(phone.chosen.all { it.song.track!!.isDownloaded }).isTrue()
        assertThat(phone.suggested).hasSize(6)
        assertThat(phone.suggested.none { it.inLibrary }).isTrue()
    }

    @Test fun `an artist skipped at once twice leaves the station`() = runTest {
        val (station, opening) = engine().start(artist)
        val victim = opening.first { it.artist != "Slowdive" }.artist
        skipped = mapOf(ArtistKey.of(victim) to Freshness.DROP_AFTER_SKIPS)
        val later = station.nextBatch() + station.nextBatch() + station.nextBatch()
        assertThat(later.map { it.artist }).doesNotContain(victim)
    }

    @Test fun `what the sheet shows is what plays, built once`() = runTest {
        val engine = engine()
        val preview = engine.preview(artist)
        assertThat(preview.firstUp).hasSize(3)
        assertThat(preview.firstUp.all { it.near == listOf("Slowdive") }).isTrue()
        assertThat(preview.leans).isNotEmpty()
        val before = asked
        val (_, songs) = engine.start(artist)
        assertThat(asked).isEqualTo(before)
        assertThat(songs.map { it.id }).containsAtLeastElementsIn(preview.firstUp.map { it.track.id })
    }

    @Test fun `several seeds share the station`() = runTest {
        val seed = RadioSeed.Many(
            songs = listOf(song, RadioSeed.Song("Band 25 song 1", "Band 25")), artists = listOf(RadioSeed.Artist("Band 26")), label = "Mine",
        )
        val songs = engine().first(36, seed)
        assertThat(songs).hasSize(36)
        assertThat(songs.first().artist).isEqualTo("Slowdive")
        assertThat(songs.map { it.artist }).containsAtLeast("Band 25", "Band 26")
    }

    @Test fun `a seed nobody knows is no station, so another engine can try`() = runTest {
        val (_, songs) = engine(down).start(RadioSeed.Song("Some song", "Nobody", "aaaaaaaaaaa"))
        assertThat(songs).isEmpty()
        val (_, artistSongs) = engine(down).start(RadioSeed.Artist("Nobody"))
        assertThat(artistSongs).isEmpty()
    }
}
