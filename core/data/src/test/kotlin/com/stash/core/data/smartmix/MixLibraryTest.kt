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
import com.stash.core.data.db.entity.TrackSkipEventEntity
import com.stash.core.data.db.entity.TrackTagEntity
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.genre.WeightedGenreCodec
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** What the phone alone tells a mix about its songs, from a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MixLibraryTest {

    private lateinit var db: StashDatabase
    private lateinit var library: MixLibrary

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
        library = MixLibrary(
            db.trackDao(), db.trackTagDao(), db.artistGenreDao(), db.listeningEventDao(), db.trackSkipEventDao(), db.recsHistoryDao(),
        ).also { it.now = { NOW } }
    }

    @After fun tearDown() = db.close()

    private suspend fun song(id: Long, artist: String, title: String, downloaded: Boolean = true, liked: Boolean = false, lastPlayed: Long? = null) =
        db.trackDao().insert(
            TrackEntity(
                id = id, title = title, artist = artist, isDownloaded = downloaded, isStreamable = !downloaded,
                stashLikedAt = if (liked) 1L else null, lastPlayed = lastPlayed?.let(Instant::ofEpochMilli),
            ),
        )

    private suspend fun genres(artist: String, vararg genres: Pair<String, Float>) = db.artistGenreDao().upsertAll(
        listOf(
            ArtistGenreEntity(artist, WeightedGenreCodec.encode(genres.map { WeightedGenre(it.first, it.second) }), ArtistGenreEntity.STATUS_TAGGED, 1L),
        ),
    )

    private suspend fun playlist(name: String, vararg songs: Long, type: PlaylistType = PlaylistType.CUSTOM) {
        val id = db.playlistDao().insert(PlaylistEntity(name = name, source = MusicSource.LOCAL, sourceId = name, type = type))
        db.playlistDao().insertAllCrossRefs(songs.map { PlaylistTrackCrossRef(id, it) })
    }

    private suspend fun plays(id: Long, times: Int, daysAgo: Int = 1) = repeat(times) {
        db.listeningEventDao().insert(ListeningEventEntity(trackId = id, startedAt = NOW - daysAgo * DAY - it))
    }

    @Test fun `only what is on the phone when nothing may stream`() = runTest {
        song(1, "Low", "Words")
        song(2, "Low", "Fear", downloaded = false)
        playlist("Mine", 1, 2)
        assertThat(library.read(onPhoneOnly = false).songs.map { it.row.id }).containsExactly(1L, 2L)
        assertThat(library.read(onPhoneOnly = true).songs.map { it.row.id }).containsExactly(1L)
    }

    @Test fun `a song is found by its words, and an artist's songs by any name in the credit`() = runTest {
        song(1, "Massive Attack", "Teardrop (Remastered 2019)")
        song(2, "Massive Attack, Tricky", "Karmacoma")
        song(3, "Madvillain", "Accordion")
        val shelf = library.read(onPhoneOnly = false)
        assertThat(shelf.find("Massive Attack", "Teardrop")?.row?.id).isEqualTo(1)
        assertThat(shelf.find("Massive Attack", "Angel")).isNull()
        assertThat(shelf.songsBy("Tricky").map { it.row.id }).containsExactly(2L)
        assertThat(shelf.songsBy("massive attack").map { it.row.id }).containsExactly(1L, 2L)
        val doom = ArtistFamily("mf doom", com.stash.core.data.recs.ArtistKey.creditKeys("Madvillain").toSet(), fromMusicBrainz = true)
        assertThat(shelf.songsBy(doom).map { it.row.id }).containsExactly(3L)
    }

    @Test fun `artists of the same genres are near, one that shares a stray tag is not`() = runTest {
        song(1, "Slowdive", "Alison"); genres("Slowdive", "shoegaze" to 1f, "dream pop" to 0.8f)
        song(2, "Ride", "Vapour Trail"); genres("Ride", "shoegaze" to 1f, "alternative rock" to 0.5f)
        song(3, "Metallica", "One"); genres("Metallica", "thrash metal" to 1f, "shoegaze" to 0.05f)
        song(4, "Unknown", "Song")
        val shelf = library.read(onPhoneOnly = false)
        val near = shelf.artistsLike(shelf.genresOf("Slowdive"), 10)
        assertThat(near.map { it.name }).containsExactly("Slowdive", "Ride").inOrder()
        assertThat(near.first().closeness).isWithin(1e-6).of(1.0)
        assertThat(shelf.artistsLike(shelf.genresOf("Unknown"), 10)).isEmpty()
    }

    @Test fun `a song's own tags speak before its artist's`() = runTest {
        song(1, "Beck", "Loser"); genres("Beck", "folk" to 1f)
        song(2, "Beck", "Morning")
        db.trackTagDao().upsert(TrackTagEntity(trackId = 1, tag = "hip-hop", weight = 1f, source = TrackTagEntity.SOURCE_TRACK, fetchedAt = 1L))
        val shelf = library.read(onPhoneOnly = false)
        val marks = library.marks(shelf, shelf.songs)
        assertThat(marks.getValue(1).genres.keys).containsNoneOf("folk", "Folk")
        assertThat(marks.getValue(1).genres).isNotEmpty()
        assertThat(marks.getValue(2).genres).isEqualTo(shelf.genresOf("Beck"))
    }

    @Test fun `playing a song speaks for it, skipping it against, and silence says nothing`() = runTest {
        song(1, "Low", "Played", lastPlayed = NOW - DAY); plays(1, 10)
        song(2, "Low", "Skipped", lastPlayed = NOW - DAY)
        repeat(4) { db.trackSkipEventDao().insert(TrackSkipEventEntity(trackId = 2, skippedAt = NOW - DAY - it, positionMs = 3_000)) }
        song(3, "Low", "Never heard")
        song(4, "Low", "Forgotten", lastPlayed = NOW - 200 * DAY)
        val shelf = library.read(onPhoneOnly = false)
        val marks = library.marks(shelf, shelf.songs)
        assertThat(marks.getValue(1).listening!!).isGreaterThan(0.6)
        assertThat(marks.getValue(2).listening!!).isLessThan(0.3)
        assertThat(marks.getValue(3).listening).isNull()
        assertThat(marks.getValue(3).discovery).isEqualTo(1.0)
        assertThat(marks.getValue(4).discovery).isEqualTo(1.0)
        assertThat(marks.getValue(1).discovery).isLessThan(0.05)
    }

    @Test fun `a liked song is preferred, then the artists and genres that are played most`() = runTest {
        song(1, "Low", "Words"); plays(1, 20); genres("Low", "slowcore" to 1f)
        song(2, "Codeine", "D"); genres("Codeine", "slowcore" to 1f)
        song(3, "Metallica", "One"); genres("Metallica", "thrash metal" to 1f)
        val shelf = library.read(onPhoneOnly = false)
        val low = shelf.preference("Low", shelf.genresOf("Low"), liked = false)!!
        val codeine = shelf.preference("Codeine", shelf.genresOf("Codeine"), liked = false)!!
        assertThat(shelf.preference("Metallica", shelf.genresOf("Metallica"), liked = true)).isEqualTo(1.0)
        assertThat(low).isGreaterThan(codeine)
        assertThat(codeine).isGreaterThan(0.5)
        assertThat(shelf.preference("Metallica", shelf.genresOf("Metallica"), liked = false)).isNull()
    }

    @Test fun `artists kept in the same playlists are near, those in more of them first`() = runTest {
        song(1, "Slowdive", "Alison"); song(2, "Ride", "Vapour Trail"); song(3, "Low", "Words"); song(4, "Metallica", "One")
        playlist("One", 1, 2, 3)
        playlist("Two", 1, 2)
        playlist("A mix of the app", 1, 4, type = PlaylistType.STASH_MIX)
        val shelf = library.read(onPhoneOnly = false)
        val near = library.artistsTogetherWith(shelf.songsBy("Slowdive")).filter { it.name != "Slowdive" }
        assertThat(near.map { it.name }).containsExactly("Ride", "Low").inOrder()
        assertThat(near[0].closeness).isGreaterThan(near[1].closeness)
        assertThat(library.artistsTogetherWith(emptyList())).isEmpty()
    }

    @Test fun `a library larger than one SQL question can hold is read whole`() = runTest {
        (1L..1_200L).forEach { song(it, "Artist ${it % 50}", "Song $it") }
        val shelf = library.read(onPhoneOnly = true)
        assertThat(library.marks(shelf, shelf.songs)).hasSize(1_200)
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val NOW = 1_800_000_000_000L
    }
}
