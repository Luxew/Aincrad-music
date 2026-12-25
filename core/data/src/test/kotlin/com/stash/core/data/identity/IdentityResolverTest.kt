package com.stash.core.data.identity

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.dao.SongToIdentify
import com.stash.core.data.db.entity.IdentityHow
import com.stash.core.data.db.entity.IdentityState
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.model.MusicSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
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

/** What is asked of MusicBrainz for a real library, in what order, and what is filed. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class IdentityResolverTest {

    private lateinit var db: StashDatabase
    private lateinit var identities: SongIdentities
    private lateinit var resolver: IdentityResolver
    private val mb = mockk<MusicBrainzClient>()
    private val asked = ArrayList<String>()
    private var now = 1_000_000_000_000L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        identities = SongIdentities(db.songIdentityDao())
        resolver = IdentityResolver(mb, db.songIdentityDao(), identities).also { it.clock = { now } }
    }

    @After fun tearDown() { db.close() }

    private suspend fun song(title: String, artist: String, isrc: String? = null, album: String = "", ms: Long = 200_000): Long =
        db.trackDao().insert(
            TrackEntity(
                title = title, artist = artist, album = album, durationMs = ms, isrc = isrc, source = MusicSource.YOUTUBE,
                isDownloaded = true, filePath = "/music/$title.opus", stashLikedAt = 1L,
            ),
        )

    private fun answer(vararg recordings: String, count: Int = recordings.size): JsonObject =
        Json.parseToJsonElement("""{"count":$count,"recordings":[${recordings.joinToString(",")}]}""").jsonObject

    private fun recording(id: String, title: String, artist: String, artistId: String, ms: Long = 200_000, isrc: String? = null) =
        """{"id":"$id","title":"$title","length":$ms,""" +
            """"artist-credit":[{"name":"$artist","artist":{"id":"$artistId","name":"$artist"}}]""" +
            (isrc?.let { ""","isrcs":["$it"]""" } ?: "") + "}"

    /** Answers each query with what [reply] gives, and keeps what was asked. */
    private fun answering(reply: (String) -> JsonObject?) {
        coEvery { mb.searchRecordings(any(), any()) } answers { firstArg<String>().also { asked += it }.let(reply) }
    }

    private suspend fun run() = resolver.identify { true }
    private suspend fun row(id: Long) = db.songIdentityDao().of(id)

    @Test fun `songs with an ISRC share one request and the rest are asked by name`() = runTest {
        val a = song("One", "Alpha", "USAAA2000001")
        val b = song("Two", "Beta", "us-aaa-20-00002")
        val c = song("Three", "Gamma")
        answering { q ->
            when {
                q.startsWith("isrc:") -> answer(
                    recording("r1", "One", "Alpha", "a1", isrc = "USAAA2000001"),
                    recording("r2", "Two", "Beta", "a2", isrc = "USAAA2000002"),
                )
                else -> answer(recording("r3", "Three", "Gamma", "a3"))
            }
        }

        val run = run()

        assertThat(asked).hasSize(2)
        assertThat(asked[0]).isAnyOf("isrc:(USAAA2000001 OR USAAA2000002)", "isrc:(USAAA2000002 OR USAAA2000001)")
        assertThat(run).isEqualTo(IdentityResolver.Run(asked = 3, left = false, unanswered = false))
        assertThat(listOf(a, b, c).map { row(it)?.recordingId }).containsExactly("r1", "r2", "r3").inOrder()
        assertThat(row(a)?.how).isEqualTo(IdentityHow.ISRC.name)
        assertThat(row(a)?.confidence).isEqualTo(RecordingMatching.SURE)
        assertThat(row(c)?.how).isEqualTo(IdentityHow.WORDS.name)
        assertThat(identities.artistOnPage("Alpha", listOf("ONE (Remastered)"))).isEqualTo("a1")
    }

    @Test fun `a song whose ISRC MusicBrainz lacks is asked by name`() = runTest {
        val a = song("One", "Alpha", "USAAA2000001")
        answering { q -> if (q.startsWith("isrc:")) answer() else answer(recording("r1", "One", "Alpha", "a1")) }

        run()

        assertThat(row(a)?.how).isEqualTo(IdentityHow.WORDS.name)
        assertThat(row(a)?.state).isEqualTo(IdentityState.CERTAIN.name)
    }

    @Test fun `an answer that doesn't say whose code is whose is asked again for each song`() = runTest {
        val a = song("One", "Alpha", "USAAA2000001")
        answering { answer(recording("r1", "One", "Alpha", "a1")) }
        coEvery { mb.searchRecordingsByIsrc("USAAA2000001") } returns answer(recording("r1", "One", "Alpha", "a1"))

        run()

        coVerify(exactly = 1) { mb.searchRecordingsByIsrc("USAAA2000001") }
        assertThat(row(a)?.how).isEqualTo(IdentityHow.ISRC.name)
    }

    @Test fun `when MusicBrainz doesn't answer nothing is filed and the songs stay due`() = runTest {
        val a = song("One", "Alpha")
        answering { null }

        assertThat(run()).isEqualTo(IdentityResolver.Run(asked = 0, left = true, unanswered = true))
        assertThat(row(a)).isNull()
    }

    @Test fun `a settled song is asked again only when its words change, and a miss after a while`() = runTest {
        val a = song("One", "Alpha")
        song("Nowhere", "Beta")
        answering { q -> if ("One" in q || "one" in q) answer(recording("r1", "One", "Alpha", "a1")) else answer() }
        run()
        assertThat(asked).hasSize(2)

        run()
        assertThat(asked).hasSize(2)

        now += IdentityResolver.ASK_AGAIN_MS + 1
        run()
        assertThat(asked).hasSize(3) // the miss only

        db.openHelper.writableDatabase.execSQL("UPDATE tracks SET album = 'New album' WHERE id = $a")
        run()
        assertThat(asked).hasSize(4)
    }

    @Test fun `of two artists of one name, a page is about the one it shows a song or an album of`() = runTest {
        song("One", "Nirvana", ms = 100_000)
        song("Two", "Nirvana", album = "Local Anaesthetic", ms = 200_000)
        answering { q ->
            if ("one" in q.lowercase()) answer(recording("r1", "One", "Nirvana", "us", 100_000)) else answer(recording("r2", "Two", "Nirvana", "uk", 200_000))
        }

        run()

        assertThat(identities.artistOnPage("Nirvana", listOf("One"))).isEqualTo("us")
        assertThat(identities.artistOnPage("Nirvana", listOf("Something", "Local Anaesthetic"))).isEqualTo("uk")
        assertThat(identities.artistOnPage("Nirvana", listOf("One", "Two"))).isNull()
        assertThat(identities.artistOnPage("Nirvana", listOf("Something", ""))).isNull()
    }

    @Test fun `a doubt waits for the listener, and what they choose is never asked again`() = runTest {
        val a = song("One", "Nirvana")
        val b = song("Two", "Nirvana")
        answering { q ->
            val title = if ("one" in q.lowercase()) "One" else "Two"
            answer(recording("us-$title", title, "Nirvana", "us"), recording("uk-$title", title, "Nirvana", "uk"))
        }
        run()
        assertThat(identities.certain(a)).isNull()
        assertThat(identities.artistOnPage("Nirvana", listOf("One"))).isNull()
        assertThat(identities.toConfirm.first().map { it.song.title }).containsExactly("One", "Two").inOrder()

        assertThat(identities.confirm(a, "uk-One")).isTrue()
        identities.noneOfThese(b)

        assertThat(identities.toConfirm.first()).isEmpty()
        assertThat(identities.artistOnPage("Nirvana", listOf("One"))).isEqualTo("uk")
        assertThat(row(a)?.how).isEqualTo(IdentityHow.LISTENER.name)
        val before = asked.size
        now += IdentityResolver.ASK_AGAIN_MS * 2
        run()
        assertThat(asked).hasSize(before)
    }

    @Test fun `voice notes are not asked about and don't come back`() = runTest {
        song("AUD-20240101-WA0001", "Unknown Artist")
        answering { error("nothing to ask") }

        run()

        assertThat(db.songIdentityDao().songsToIdentify(now - 1, 10)).isEmpty()
    }

    @Test fun `a stop leaves the rest for the next run`() = runTest {
        song("One", "Alpha"); song("Two", "Beta")
        answering { answer() }
        var turns = 0

        val run = resolver.identify { ++turns <= 1 }

        assertThat(run).isEqualTo(IdentityResolver.Run(asked = 1, left = true, unanswered = false))
    }

    @Test fun `one song of each unknown artist goes before the rest`() {
        fun s(id: Long, artist: String) = SongToIdentify(id, "T$id", artist, "", 0, null, "")

        val order = IdentityResolver.newArtistsFirst(
            listOf(s(1, "Alpha"), s(2, "Alpha"), s(3, "Known"), s(4, "Beta feat. Alpha")),
            known = setOf(identityKey("Known")),
        )

        assertThat(order.map { it.id }).containsExactly(1L, 4L, 2L, 3L).inOrder()
    }

    @Test fun `the search needs the title and the artist, and the rest only ranks`() {
        assertThat(IdentityResolver.query(SongFacts("AC/DC Song (Live)", "Alpha feat. Beta", "The Album (Deluxe)", 100_000, null)))
            .isEqualTo("""+recording:"ac dc song" +artist:"Alpha" dur:[95000 TO 105000] release:"the album"""")
    }

    @Test fun `only a well-formed ISRC is one`() {
        assertThat(IdentityResolver.isrc("us-aaa-20-00001")).isEqualTo("USAAA2000001")
        assertThat(IdentityResolver.isrc("12345")).isNull()
        assertThat(IdentityResolver.isrc(null)).isNull()
    }
}
