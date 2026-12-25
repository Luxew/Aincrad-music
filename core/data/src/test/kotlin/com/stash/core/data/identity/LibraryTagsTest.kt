package com.stash.core.data.identity

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.ArtistGenreEntity
import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.db.entity.TrackTagEntity
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.genre.WeightedGenreCodec
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.model.MusicSource
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which songs and artists are asked about by id, and what an answer, an empty one and none change. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class LibraryTagsTest {

    private lateinit var db: StashDatabase
    private lateinit var tags: LibraryTags
    private val mb = mockk<MusicBrainzClient>()
    private val recordingsAsked = ArrayList<String>()
    private val artistsAsked = ArrayList<List<String>>()
    private var recordings: JsonObject? = json("{}")
    private var artists: JsonObject? = json("{}")
    private var now = 2_000_000_000_000L

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        coEvery { mb.searchRecordings(any(), any()) } answers { recordingsAsked += firstArg<String>(); recordings }
        coEvery { mb.searchArtistsByIds(any()) } answers { artistsAsked += firstArg<List<String>>(); artists }
        tags = LibraryTags(mb, db.songIdentityDao(), db.artistGenreDao()).also { it.clock = { now } }
    }

    @After fun tearDown() { db.close() }

    private suspend fun song(title: String, artist: String, recording: String? = null, artistId: String? = null): Long {
        val id = db.trackDao().insert(
            TrackEntity(
                title = title, artist = artist, durationMs = 200_000, source = MusicSource.YOUTUBE,
                isDownloaded = true, filePath = "/music/$title.opus", stashLikedAt = 1L,
            ),
        )
        if (recording != null) {
            db.songIdentityDao().save(
                listOf(
                    SongIdentityEntity(
                        trackId = id, state = "CERTAIN", how = "ISRC", confidence = 100, recordingId = recording,
                        artistId = artistId, artistKey = identityKey(artist), askedAs = "", checkedAt = 1,
                    ),
                ),
            )
        }
        return id
    }

    private suspend fun tagsOf(id: Long) = db.trackTagDao().getByTrack(id).associate { it.tag to it.source }
    private suspend fun genresOf(artist: String) = db.artistGenreDao().get(artist)
    private fun genres(vararg names: String) = WeightedGenreCodec.encode(names.map { WeightedGenre(it, 1f) })

    @Test fun `placed songs are asked about together, by id, and once`() = runTest {
        val teen = song("Teen", "Nirvana", "r1", "a1")
        val love = song("Love", "Nirvana", "r2", "a1")
        val unknown = song("Who", "Nobody")
        recordings = json("""{"recordings":[{"id":"r1","first-release-date":"1991","tags":[{"count":3,"name":"grunge"}]}]}""")
        artists = json("""{"artists":[{"id":"a1","tags":[{"count":9,"name":"rock"}]}]}""")

        assertThat(tags.songs { true }).isTrue()
        assertThat(tags.songs { true }).isTrue()

        assertThat(recordingsAsked).containsExactly("rid:(r2 OR r1)")
        assertThat(artistsAsked).containsExactly(listOf("a1"))
        assertThat(tagsOf(teen)).containsExactly("grunge", "TRACK", "rock", "ARTIST", "90s", "TRACK")
        assertThat(tagsOf(love)).containsExactly("rock", "ARTIST")
        assertThat(tagsOf(unknown)).isEmpty()
    }

    @Test fun `an answer with nothing keeps the tags there are, and no answer leaves the songs due`() = runTest {
        val id = song("Teen", "Nirvana", "r1", "a1")
        recordings = json("""{"recordings":[{"id":"r1","tags":[{"count":3,"name":"grunge"}]}]}""")
        tags.songs { true }

        now += LibraryTags.ASK_AGAIN_MS + 1
        recordings = null
        assertThat(tags.songs { true }).isFalse()
        recordings = json("""{"recordings":[]}""")
        assertThat(tags.songs { true }).isTrue()

        assertThat(recordingsAsked).hasSize(3)
        assertThat(tagsOf(id)).containsExactly("grunge", "TRACK")
    }

    @Test fun `a song with tags from Last fm keeps them, one it had none for is asked about`() = runTest {
        val tagged = song("Teen", "Nirvana", "r1", "a1")
        val untaggable = song("Love", "Nirvana", "r2", "a1")
        db.trackTagDao().replaceForTrack(tagged, listOf(TrackTagEntity(tagged, "seattle", 1f, "TRACK", 1)))
        db.trackTagDao().replaceForTrack(untaggable, listOf(TrackTagEntity(untaggable, "__untaggable__", 0f, "ARTIST", 1)))
        recordings = json("""{"recordings":[{"id":"r2","tags":[{"count":3,"name":"grunge"}]}]}""")

        tags.songs { true }

        assertThat(recordingsAsked).containsExactly("rid:(r2)")
        assertThat(tagsOf(tagged)).containsExactly("seattle", "TRACK")
        assertThat(tagsOf(untaggable)).containsExactly("grunge", "TRACK")
    }

    @Test fun `it stops when told to`() = runTest {
        song("Teen", "Nirvana", "r1", "a1")
        assertThat(tags.songs { false }).isTrue()
        assertThat(tags.artists { false }).isTrue()
        assertThat(recordingsAsked).isEmpty()
        assertThat(artistsAsked).isEmpty()
    }

    @Test fun `an artist's genres are filed with who said so and by which id`() = runTest {
        song("Teen", "Nirvana", "r1", "a1")
        song("Who", "Nobody")
        artists = json("""{"artists":[{"id":"a1","tags":[{"count":9,"name":"grunge"},{"count":9,"name":"seen live"}]}]}""")

        assertThat(tags.artists { true }).isTrue()
        assertThat(tags.artists { true }).isTrue()

        assertThat(artistsAsked).containsExactly(listOf("a1"))
        val row = genresOf("Nirvana")!!
        assertThat(WeightedGenreCodec.decode(row.genres).map { it.genre }).containsExactly("grunge")
        assertThat(listOf(row.status, row.source, row.sourceId)).containsExactly("TAGGED", "musicbrainz", "a1").inOrder()
        // Not asked about, so nothing is said of them.
        assertThat(genresOf("Nobody")).isNull()
    }

    @Test fun `two artists of one name get no genres from the name`() = runTest {
        song("Teen", "Nirvana", "r1", "a1")
        song("Rainbow Chaser", "Nirvana", "r2", "a2")
        assertThat(tags.artists { true }).isTrue()
        assertThat(artistsAsked).isEmpty()
        assertThat(genresOf("Nirvana")).isNull()
    }

    @Test fun `an answer without genres keeps the old ones and where they came from`() = runTest {
        song("Teen", "Nirvana", "r1", "a1")
        db.artistGenreDao().upsertAll(listOf(ArtistGenreEntity("Nirvana", genres("grunge"), "TAGGED", fetchedAt = 1)))

        tags.artists { true }

        val row = genresOf("Nirvana")!!
        assertThat(WeightedGenreCodec.decode(row.genres).map { it.genre }).containsExactly("grunge")
        assertThat(row.source).isEqualTo("lastfm")
        assertThat(row.fetchedAt).isEqualTo(now)
    }

    @Test fun `an artist without genres is marked so, and no answer writes nothing`() = runTest {
        song("Teen", "Nirvana", "r1", "a1")
        artists = null
        assertThat(tags.artists { true }).isFalse()
        assertThat(genresOf("Nirvana")).isNull()

        artists = json("{}")
        assertThat(tags.artists { true }).isTrue()
        assertThat(genresOf("Nirvana")!!.status).isEqualTo("UNTAGGABLE")
    }
}
