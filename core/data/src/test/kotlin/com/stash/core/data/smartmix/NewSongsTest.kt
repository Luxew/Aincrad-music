package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.mix.v2.MixPicks
import com.stash.core.data.mix.v2.Seed
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.SongKey
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

/** The songs Daily Discover and the Mix Builder's mixes look for, from made-up sources. */
class NewSongsTest {

    private val library = mockk<MixLibrary>()
    private val limits = mockk<MixLimits>()
    private var barred = Barred.NOTHING
    private var off: Set<OutsideSource> = emptySet()
    private var day = LocalDate.of(2026, 12, 25)

    /** A source that names ten artists near any other, and four songs by each. */
    private val near = object : CandidateProvider {
        override val source = MixSource.YOUTUBE_MUSIC
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth) =
            (1..10).map { RelatedArtist("${seed.name} near $it", 1.0 - it * 0.05, "UC${seed.name}$it") }
        override suspend fun songsBy(artist: RelatedArtist) = (1..4).map { FoundSong(artist.name, "Song $it") }
        override suspend fun relatedSongs(seed: SeedSong) = (1..12).map { FoundSong("Beside ${seed.title}", "Song $it", closeness = 1.0 - it * 0.05) }
    }

    /** Answers every question about tags with [says]; null is no answer. */
    private class Tags(override val source: MixSource, var says: (List<String>) -> List<TaggedSong>?) : TagSource {
        val asked = ArrayList<Pair<List<String>, IntRange?>>()
        override suspend fun tagged(tags: List<String>, years: IntRange?): List<TaggedSong>? {
            asked += tags to years
            return says(tags)
        }
    }

    private val listenBrainz = Tags(MixSource.LISTENBRAINZ) { emptyList() }
    private val musicBrainz = Tags(MixSource.MUSICBRAINZ) { emptyList() }

    private fun songs(vararg providers: CandidateProvider = arrayOf(near)) = SourceNewSongs(
        providers.toSet(), setOf(musicBrainz, listenBrainz), library, limits, SourceSwitches { it !in off },
    ).also { it.today = { day } }

    @Before fun setUp() {
        coEvery { limits.read() } answers { barred }
        coEvery { library.read(any()) } returns LibraryShelf.EMPTY
    }

    private fun tagged(artist: String, title: String, vararg tags: String, year: Int? = null, known: Double? = null) =
        TaggedSong(artist, title, tags.mapIndexed { i, t -> LastFmTag(t, 1f - i * 0.1f) }, year = year, known = known)

    @Test fun `artists near the ones played, a few of each, and others another day`() = runTest {
        val first = songs().nearArtists(listOf("Low", "Codeine"))
        assertThat(first.map { it.seedArtist }.toSet()).containsExactly("Low", "Codeine")
        assertThat(first.map { it.artist }.distinct()).hasSize(10)
        assertThat(first.groupBy { it.artist }.values.map { it.size }.toSet()).containsExactly(3)
        assertThat(songs().nearArtists(listOf("Low", "Codeine"))).isEqualTo(first)
        day = day.plusDays(1)
        assertThat(songs().nearArtists(listOf("Low", "Codeine")).map { it.artist }.toSet()).isNotEqualTo(first.map { it.artist }.toSet())
    }

    @Test fun `an artist or a song said no to is never looked for`() = runTest {
        barred = Barred(setOf(SongKey.of("Low near 2", "Song 1")), emptySet(), artists = setOf(ArtistKey.of("Low near 1")))
        val found = songs().nearArtists(listOf("Low"))
        assertThat(found.map { it.artist }).doesNotContain("Low near 1")
        assertThat(found.filter { it.artist == "Low near 2" }.map { it.title }).doesNotContain("Song 1")
        barred = Barred(emptySet(), emptySet(), artists = setOf(ArtistKey.of("Beside Words")))
        assertThat(songs().nearSongs(listOf("Low" to "Words"))).isEmpty()
    }

    @Test fun `songs near a song name the song they came from`() = runTest {
        val found = songs().nearSongs(listOf("Low" to "Words", "Low" to "Fear"))
        assertThat(found.take(2).map { it.seedArtist }).containsExactly("Low - Words", "Low - Fear").inOrder()
        assertThat(found).hasSize(20)
    }

    @Test fun `a source that fails is no songs, not an error`() = runTest {
        val broken = object : CandidateProvider {
            override val source = MixSource.LISTENBRAINZ
            override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = throw java.io.IOException("down")
        }
        assertThat(songs(broken).nearArtists(listOf("Low"))).isEmpty()
        assertThat(songs(broken, near).nearArtists(listOf("Low"))).isNotEmpty()
    }

    @Test fun `only songs that are every genre asked for`() = runTest {
        listenBrainz.says = { listOf(tagged("A", "Both", "shoegaze", "dream pop"), tagged("B", "One", "shoegaze"), tagged("C", "Other", "metal")) }
        val found = songs().fitting(MixPicks(genres = listOf("shoegaze", "dream pop")))
        assertThat(found.songs.map { it.title }).containsExactly("Both")
        assertThat(listenBrainz.asked.map { it.first }).containsExactly(listOf("shoegaze", "dream pop"))
    }

    @Test fun `two genres blended are two small mixes in turns`() = runTest {
        listenBrainz.says = { tags -> (1..3).map { tagged("${tags.first()} $it", "Song", tags.first()) } }
        val found = songs().fitting(MixPicks(genres = listOf("shoegaze", "jazz"), blend = true))
        assertThat(found.songs.map { it.artist.substringBefore(' ') }).containsExactly("shoegaze", "jazz", "shoegaze", "jazz", "shoegaze", "jazz").inOrder()
    }

    @Test fun `with years, a song no one dates is left out`() = runTest {
        listenBrainz.says = {
            listOf(tagged("A", "In", "shoegaze", year = 1991), tagged("B", "Out", "shoegaze", year = 2004), tagged("C", "Unknown", "shoegaze"))
        }
        val found = songs().fitting(MixPicks(genres = listOf("shoegaze"), years = 1990..1999))
        assertThat(found.songs.map { it.title }).containsExactly("In")
        assertThat(found.songs.single().year).isEqualTo(1991)
    }

    @Test fun `MusicBrainz is asked when ListenBrainz has few, and not when it has enough`() = runTest {
        musicBrainz.says = { listOf(tagged("M", "Theirs", "shoegaze")) }
        listenBrainz.says = { listOf(tagged("L", "Ours", "shoegaze", known = 0.9)) }
        assertThat(songs().fitting(MixPicks(genres = listOf("shoegaze"))).songs.map { it.title }).containsExactly("Ours", "Theirs").inOrder()
        musicBrainz.asked.clear()
        listenBrainz.says = { (1..100).map { tagged("L$it", "Ours", "shoegaze") } }
        assertThat(songs().fitting(MixPicks(genres = listOf("shoegaze"))).songs).hasSize(100)
        assertThat(musicBrainz.asked).isEmpty()
    }

    @Test fun `a song that sounds like the ones picked goes first`() = runTest {
        listenBrainz.says = { listOf(tagged("A", "Far", "shoegaze"), tagged("Beside Alison", "Song 1", "shoegaze")) }
        val found = songs().fitting(MixPicks(genres = listOf("shoegaze"), seeds = listOf(Seed("Slowdive", "Alison"))))
        assertThat(found.songs.map { it.artist }).containsExactly("Beside Alison", "A").inOrder()
        assertThat(songs().fitting(MixPicks(seeds = listOf(Seed("Slowdive", "Alison")))).songs).hasSize(12)
    }

    @Test fun `with no one who knows tags, a genre is found through the listener's artists of it`() = runTest {
        listenBrainz.says = { null }
        musicBrainz.says = { null }
        val index = ArtistGenreIndex.of(
            listOf("Ride", "Lush", "Metallica").associate {
                it to listOf(WeightedGenre(if (it == "Metallica") "metal" else "shoegaze", 1f))
            },
        )
        val mine = listOf("Ride", "Lush", "Metallica").mapIndexed { i, a -> LibrarySong(TrackEntity(id = i + 1L, title = "T", artist = a)) }
        coEvery { library.read(any()) } returns LibraryShelf(mine, index, emptyMap())
        val shared = object : CandidateProvider {
            override val source = MixSource.YOUTUBE_MUSIC
            override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth) =
                listOf(RelatedArtist("Slowdive", 1.0), RelatedArtist("Only ${seed.name}", 1.0))
            override suspend fun songsBy(artist: RelatedArtist) = listOf(FoundSong(artist.name, "Song"))
        }
        assertThat(songs(shared).fitting(MixPicks(genres = listOf("shoegaze"))).songs.map { it.artist }).containsExactly("Slowdive")
        // Nothing but tags says a year or a mood.
        assertThat(songs(shared).fitting(MixPicks(genres = listOf("shoegaze"), years = 1990..1999)).songs).isEmpty()
        assertThat(songs(shared).fitting(MixPicks(moods = listOf("chill"))).songs).isEmpty()
        // One artist alone is a hunch.
        assertThat(songs(shared).fitting(MixPicks(genres = listOf("metal"))).songs).isEmpty()
    }

    @Test fun `it can look while any of its places is on`() = runTest {
        assertThat(songs().canLook()).isTrue()
        off = setOf(OutsideSource.YOUTUBE_MUSIC, OutsideSource.LISTENBRAINZ)
        assertThat(songs().canLook()).isTrue()
        off = OutsideSource.entries.toSet() - OutsideSource.WIKIPEDIA
        assertThat(songs().canLook()).isFalse()
    }
}
