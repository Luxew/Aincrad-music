package com.stash.core.data.smartmix

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.prefs.StashMixPreference
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.SongKey
import com.stash.core.data.repository.MusicRepository
import com.stash.core.model.PlaylistType
import com.stash.core.model.Track
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

/** What is kept of the mixes, over a real database. What goes in each is [SmartMixBuilderTest]'s. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MixRepositoryTest {

    private lateinit var db: StashDatabase
    private lateinit var repo: MixRepository
    private val builder = mockk<SmartMixBuilder>()
    private val music = mockk<MusicRepository>()
    private val playable = mockk<PlayableNow>()
    private val limits = mockk<MixLimits>()
    private val enabled = mockk<StashMixPreference>()

    private var today = LocalDate.of(2026, 12, 23) // a Wednesday
    private var onPhone = false
    private var streams = true
    private var on = true
    private var genres = listOf("shoegaze")

    /** What the next making has: library rows by id, and new songs by name. Null: too little to make it. */
    private var next: (MixKey) -> List<Any>? = { listOf(1L, 2L, "New ${it.kind}") }

    private val weekly = MixKey(MixKind.WEEKLY)
    private val discover = MixKey(MixKind.DISCOVER)

    private fun candidate(what: Any): MixCandidate {
        val song = if (what is Long) {
            FoundSong("Artist $what", "Song $what", track = Track(id = what, title = "Song $what", artist = "Artist $what"))
        } else {
            FoundSong("Someone", "$what", videoId = "v" + Integer.toHexString(what.hashCode()).padStart(10, '0'))
        }
        return SmartMixEngine.candidate(song, SongFacts(), MixReason.NearArtist(listOf("Artist 1")), 1L)
    }

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
        (1L..6L).forEach { db.trackDao().insert(TrackEntity(id = it, title = "Song $it", artist = "Artist $it", isStreamable = true)) }
        coEvery { builder.make(any(), any(), any()) } answers {
            next(firstArg())?.let { BuiltMix(MixParams(seeds = listOf("Artist 1"), onPhone = thirdArg()), it.map(::candidate), listOf(candidate("Spare")), listOf(candidate("Idea"))) }
        }
        coEvery { builder.genres(any()) } answers { genres }
        coEvery { music.ensureTrackPersisted(any()) } coAnswers {
            val t = firstArg<Track>()
            db.trackDao().findByYoutubeId(t.youtubeId!!)?.id
                ?: db.trackDao().insert(TrackEntity(title = t.title, artist = t.artist, youtubeId = t.youtubeId, isStreamable = true))
        }
        coEvery { playable.onPhoneOnly() } answers { onPhone }
        coEvery { playable.streams() } answers { streams }
        coEvery { enabled.current() } answers { on }
        // What the listener says, as MixLimits reads it, without the skips and the blocklist.
        coEvery { limits.read() } coAnswers {
            val said = db.mixTasteDao().all().mapNotNull(MixTaste::of)
            Barred(
                songKeys = said.filterIsInstance<MixTaste.NotSong>().map { SongKey.of(it.artist, it.title) }.toSet(),
                videoIds = emptySet(),
                artists = said.filterIsInstance<MixTaste.NotArtist>().map { ArtistKey.of(it.name) }.toSet(),
            )
        }
        var dice = 100L
        repo = MixRepository(builder, db.mixRunDao(), db.mixTasteDao(), limits, db.playlistDao(), db.trackDao(), music, playable, enabled).also {
            it.now = { today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli() }
            it.zone = { ZoneOffset.UTC }
            it.roll = { dice++ }
        }
    }

    @After fun tearDown() = db.close()

    private suspend fun mix(key: MixKey) = repo.observe().first().firstOrNull { it.key == key }
    private suspend fun names() = repo.observe().first().map { it.name }
    private suspend fun titles(key: MixKey) = db.playlistDao().getTracksForPlaylist(mix(key)!!.playlistId).map { it.title }

    @Test fun `the first time every mix is made, each in its playlist`() = runTest {
        assertThat(repo.renewDue()).isEqualTo(4)
        assertThat(names()).containsExactly("Weekly Mix", "Discover Mix", "My Taste", "Shoegaze Mix").inOrder()
        assertThat(titles(weekly)).containsExactly("Song 1", "Song 2", "New WEEKLY").inOrder()
        assertThat(mix(weekly)!!.songs).isEqualTo(3)
        assertThat(mix(weekly)!!.params.seeds).containsExactly("Artist 1")
        val row = db.playlistDao().getById(mix(weekly)!!.playlistId)!!
        assertThat(row.type).isEqualTo(PlaylistType.STASH_MIX)
        assertThat(MixKey.ofPlaylist(row.sourceId)).isEqualTo(weekly)
        // The making has its songs in order with their reasons, then what it left out.
        val songs = db.mixRunDao().songsOf(db.mixRunDao().runsOf("weekly").single().id)
        assertThat(songs.map { it.title to it.chosen })
            .containsExactly("Song 1" to true, "Song 2" to true, "New WEEKLY" to true, "Spare" to false, "Idea" to false).inOrder()
        assertThat(songs.map { it.brought }).containsExactly(false, false, true, false, false).inOrder()
        assertThat(songs.filter { it.suggested }.map { it.title to it.trackId }).containsExactly("Idea" to null)
        assertThat(songs.first().reason).contains("near_artist")
    }

    @Test fun `each is made again when its time comes, and not before`() = runTest {
        repo.renewDue()
        assertThat(repo.renewDue()).isEqualTo(0)
        today = today.plusDays(1)
        assertThat(repo.renewDue()).isEqualTo(1) // Discover Mix
        today = LocalDate.of(2026, 12, 28) // Monday
        assertThat(repo.renewDue()).isEqualTo(4)
        assertThat(db.mixRunDao().runsOf("weekly")).hasSize(2)
    }

    @Test fun `a new one keeps the one before, which can be gone back to`() = runTest {
        repo.renewDue()
        assertThat(mix(weekly)!!.hasEarlier).isFalse()
        next = { listOf(3L, 4L) }
        assertThat(repo.renew(weekly)).isTrue()
        assertThat(titles(weekly)).containsExactly("Song 3", "Song 4").inOrder()
        assertThat(mix(weekly)!!.hasEarlier).isTrue()
        assertThat(repo.showOther(weekly)).isTrue()
        assertThat(titles(weekly)).containsExactly("Song 1", "Song 2", "New WEEKLY").inOrder()
        assertThat(mix(weekly)!!.hasEarlier to mix(weekly)!!.hasLater).isEqualTo(false to true)
        assertThat(repo.showOther(weekly)).isFalse()
        assertThat(repo.showOther(weekly, later = true)).isTrue()
        assertThat(titles(weekly)).containsExactly("Song 3", "Song 4").inOrder()
    }

    @Test fun `with too little to make a new one, the one there was stays`() = runTest {
        repo.renewDue()
        next = { null }
        assertThat(repo.renew(weekly)).isFalse()
        today = today.plusDays(1)
        assertThat(repo.renewDue()).isEqualTo(0)
        assertThat(titles(weekly)).hasSize(3)
        assertThat(names()).hasSize(4)
    }

    @Test fun `only the last five are kept, and the songs of the others go with them`() = runTest {
        for (n in 1..7) {
            next = { listOf(1L, "In all of them", "Only in $n") }
            repo.renew(weekly)
        }
        assertThat(db.mixRunDao().runsOf("weekly")).hasSize(5)
        val left = (7L..20L).mapNotNull { db.trackDao().getById(it)?.title }
        assertThat(left).containsExactlyElementsIn(listOf("In all of them") + (3..7).map { "Only in $it" })
    }

    @Test fun `without a connection a mix that exists waits for one, but not for ever`() = runTest {
        repo.renewDue()
        onPhone = true
        today = today.plusDays(7)
        assertThat(repo.renewDue()).isEqualTo(0)
        today = today.plusDays(3)
        assertThat(repo.renewDue()).isEqualTo(4)
        assertThat(mix(weekly)!!.params.onPhone).isTrue()
    }

    @Test fun `in Download mode there is nothing to wait for`() = runTest {
        repo.renewDue()
        onPhone = true
        streams = false
        today = today.plusDays(1)
        assertThat(repo.renewDue()).isEqualTo(1)
    }

    @Test fun `a genre that is no longer one of the most played loses its mix, and gets it back`() = runTest {
        repo.renewDue()
        genres = listOf("dub")
        today = today.plusDays(1)
        repo.renewDue()
        assertThat(names()).contains("Shoegaze Mix") // its week isn't over
        today = today.plusDays(7)
        repo.renewDue()
        assertThat(names()).containsExactly("Weekly Mix", "Discover Mix", "My Taste", "Dub Mix").inOrder()
        genres = listOf("dub", "shoegaze")
        today = today.plusDays(7)
        repo.renewDue()
        assertThat(names()).containsExactly("Weekly Mix", "Discover Mix", "My Taste", "Dub Mix", "Shoegaze Mix").inOrder()
    }

    @Test fun `once history is cleared nothing made from it is left`() = runTest {
        repo.renewDue()
        repo.renew(weekly)
        next = { if (it == weekly) null else listOf(5L) }
        repo.remakeAll()
        assertThat(names()).containsExactly("Discover Mix", "My Taste", "Shoegaze Mix").inOrder()
        assertThat(db.mixRunDao().runsOf("weekly")).isEmpty()
        assertThat(db.mixRunDao().runsOf("discover")).hasSize(1)
        assertThat(titles(discover)).containsExactly("Song 5")
        assertThat((7L..20L).mapNotNull { db.trackDao().getById(it) }).isEmpty() // what the makings brought
        next = { listOf(6L) }
        repo.renewDue()
        assertThat(titles(weekly)).containsExactly("Song 6")
    }

    @Test fun `clearing history doesn't bring back the mix of a genre that had gone`() = runTest {
        repo.renewDue()
        genres = listOf("dub")
        today = today.plusDays(7)
        repo.renewDue()
        repo.remakeAll()
        assertThat(names()).containsExactly("Weekly Mix", "Discover Mix", "My Taste", "Dub Mix").inOrder()
        assertThat(db.mixRunDao().runsOf("genre:shoegaze")).isEmpty()
    }

    @Test fun `the page of a mix says why each song is in it, and what couldn't be`() = runTest {
        repo.renewDue()
        val said = repo.observeSongs(weekly).first()
        assertThat(said.reasons).hasSize(3)
        assertThat(said.reasons[1L]).isEqualTo(MixReason.NearArtist(listOf("Artist 1")))
        assertThat(said.ideas).containsExactly(MixIdea("Idea", "Someone", MixReason.NearArtist(listOf("Artist 1"))))
        repo.say(MixTaste.NotSong("Idea", "Someone"))
        assertThat(repo.observeSongs(weekly).first().ideas).isEmpty()
    }

    @Test fun `a song said no to leaves every mix at once, and the library keeps it`() = runTest {
        repo.renewDue()
        repo.say(MixTaste.NotSong("Song 1", "Artist 1"))
        assertThat(titles(weekly)).containsExactly("Song 2", "New WEEKLY").inOrder()
        assertThat(titles(discover)).containsExactly("Song 2", "New DISCOVER").inOrder()
        assertThat(db.trackDao().getById(1)).isNotNull()
        assertThat(repo.tastes.first()).containsExactly(MixTaste.NotSong("Song 1", "Artist 1"))
    }

    @Test fun `an artist not to recommend leaves them too, and doesn't come back with an earlier making`() = runTest {
        repo.renewDue()
        next = { listOf(3L, 4L) }
        repo.renew(weekly)
        repo.say(MixTaste.NotArtist("Artist 2"))
        assertThat(titles(weekly)).containsExactly("Song 3", "Song 4").inOrder()
        assertThat(titles(discover)).containsExactly("Song 1", "New DISCOVER").inOrder()
        assertThat(repo.showOther(weekly)).isTrue()
        assertThat(titles(weekly)).containsExactly("Song 1", "New WEEKLY").inOrder()
    }

    @Test fun `less changes nothing until the next making, and what was said can be taken back`() = runTest {
        repo.renewDue()
        repo.say(MixTaste.LessArtist("Artist 1"))
        assertThat(titles(weekly)).hasSize(3)
        repo.unsay(MixTaste.LessArtist("Artist 1"))
        assertThat(repo.tastes.first()).isEmpty()
    }

    @Test fun `switched off, none is made, and clearing history leaves none`() = runTest {
        repo.renewDue()
        on = false
        today = today.plusDays(8)
        assertThat(repo.renewDue()).isEqualTo(0)
        repo.remakeAll()
        assertThat(names()).isEmpty()
        assertThat(db.mixRunDao().observeRuns().first()).isEmpty()
    }

    @Test fun `the switch hides them and brings them back`() = runTest {
        repo.renewDue()
        db.playlistDao().setActiveForSmartMixes(false)
        assertThat(names()).isEmpty()
        db.playlistDao().setActiveForSmartMixes(true)
        assertThat(names()).hasSize(4)
        coVerify(exactly = 4) { builder.make(any(), any(), any()) }
    }
}
