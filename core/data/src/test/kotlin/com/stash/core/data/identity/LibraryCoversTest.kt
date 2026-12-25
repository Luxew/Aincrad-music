package com.stash.core.data.identity

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.backcover.CaaImage
import com.stash.core.data.backcover.CaaListing
import com.stash.core.data.backcover.CoverArtArchiveClient
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.model.MusicSource
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which songs get the archive's cover, and which keep what they have. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class LibraryCoversTest {

    private lateinit var db: StashDatabase
    private lateinit var covers: LibraryCovers
    private val asked = ArrayList<String>()
    private var now = 2_000_000_000_000L

    /** What the archive has: listings by id. An id that isn't here has no cover; [down] answers nothing. */
    private val listings = HashMap<String, CaaListing>()
    private var down = false

    private val archive = object : CoverArtArchiveClient {
        override suspend fun release(mbid: String) = answer(mbid)
        override suspend fun releaseGroup(mbid: String) = answer(mbid)
        private fun answer(mbid: String): CaaListing? {
            asked += mbid
            return if (down) null else listings[mbid] ?: CaaListing.NONE
        }
    }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        covers = LibraryCovers(archive, db.songIdentityDao(), db.playlistDao()).also { it.clock = { now } }
    }

    @After fun tearDown() { db.close() }

    private suspend fun song(
        title: String,
        url: String? = null,
        file: String? = null,
        release: String? = "rel",
        group: String? = "grp",
        state: String = "CERTAIN",
    ): Long {
        val id = db.trackDao().insert(
            TrackEntity(
                title = title, artist = "Nirvana", album = "Nevermind", durationMs = 200_000, source = MusicSource.YOUTUBE,
                albumArtUrl = url, albumArtPath = file, isDownloaded = true, filePath = "/music/$title.opus", stashLikedAt = 1L,
            ),
        )
        db.songIdentityDao().save(
            listOf(
                SongIdentityEntity(
                    trackId = id, state = state, how = "ISRC", recordingId = "r$id", releaseId = release, releaseGroupId = group,
                    artistKey = "nirvana", askedAs = "", checkedAt = 1,
                ),
            ),
        )
        return id
    }

    private fun listing(id: String, front: Boolean = true) =
        CaaListing(listOf(CaaImage(listOf("Front"), front, !front, "https://coverartarchive.org/release/$id/1-1200.jpg")), id)

    private suspend fun url(id: Long) = db.trackDao().getById(id)!!.albumArtUrl

    @Test fun `songs without a cover or with a video frame get their album's, in one request`() = runTest {
        listings["rel"] = listing("rel")
        val none = song("Teen")
        val still = song("Bloom", url = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg")
        val good = song("Breed", url = "https://i.scdn.co/image/ab67616d0000b273aa")
        val filed = song("Lithium", url = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", file = "/art/1.jpg")
        val doubtful = song("Polly", state = "DOUBTFUL")

        covers.fill { true }
        covers.fill { true }

        assertThat(asked).containsExactly("rel")
        val cover = "https://coverartarchive.org/release/rel/1-500.jpg"
        assertThat(listOf(url(none), url(still))).containsExactly(cover, cover)
        assertThat(url(good)).contains("scdn")
        assertThat(url(filed)).contains("ytimg")
        assertThat(url(doubtful)).isNull()
    }

    @Test fun `a release without a front cover falls back to its album, and none leaves the song as it was`() = runTest {
        listings["rel"] = listing("rel", front = false)
        listings["grp"] = listing("main")
        val a = song("Teen")
        val b = song("Rare", url = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", release = "other", group = null)

        covers.fill { true }

        assertThat(asked).containsExactly("rel", "grp", "other")
        assertThat(url(a)).isEqualTo("https://coverartarchive.org/release/main/1-500.jpg")
        assertThat(url(b)).contains("ytimg")
    }

    @Test fun `an album without a cover is asked about again much later`() = runTest {
        song("Teen", group = null)
        covers.fill { true }
        covers.fill { true }
        assertThat(asked).hasSize(1)
        now += LibraryCovers.ASK_AGAIN_MS + 1
        covers.fill { true }
        assertThat(asked).hasSize(2)
    }

    @Test fun `when the archive is down it gives up soon and every song stays due`() = runTest {
        repeat(6) { song("Song $it", release = "rel$it", group = null) }
        down = true
        covers.fill { true }
        assertThat(asked).hasSize(LibraryCovers.MAX_SILENT)

        down = false
        asked.clear()
        covers.fill { true }
        assertThat(asked).hasSize(6)
    }

    @Test fun `it stops when told to`() = runTest {
        song("Teen")
        covers.fill { false }
        assertThat(asked).isEmpty()
    }
}
