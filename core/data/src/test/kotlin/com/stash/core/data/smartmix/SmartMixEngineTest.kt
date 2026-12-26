package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import org.junit.Test

/** The marks and the order of docs/SMART_MIX.md, without a library or a network. */
class SmartMixEngineTest {

    @Test fun `asking for less takes its part off the score`() {
        val song = FoundSong("Lush", "Ladykillers")
        val as0 = SmartMixEngine.candidate(song, SongFacts(), MixReason.BySeed("Lush"), 1L)
        val less = SmartMixEngine.candidate(song, SongFacts(), MixReason.BySeed("Lush"), 1L, lean = -Barred.LESS)
        assertThat(as0.score - less.score).isWithin(1e-9).of(Barred.LESS)
    }

    private fun candidate(artist: String, title: String = "Song", score: Double = 0.5, album: String = "") =
        MixCandidate(FoundSong(artist, title, videoId = "v-$artist-$title", album = album), SongFacts(), MixReason.BySeed(artist), score)

    /** Plays [count] songs of [from], each once, and gives the artists in order. */
    private fun play(from: List<MixCandidate>, count: Int, order: MixOrder = MixOrder()): List<MixCandidate> {
        val left = from.toMutableList()
        return List(count) { order.best(left)!!.also { left -= it; order.place(it) } }
    }

    @Test fun `the weights are the ones of the plan and add up to one`() {
        val w = MixWeights()
        assertThat(w.relation + w.genre + w.listening + w.preference + w.discovery + w.diversity).isWithin(1e-9).of(1.0)
        assertThat(SmartMixEngine.score(SongFacts(1.0, 1.0, 1.0, 1.0, 1.0))).isWithin(1e-9).of(0.95)
        assertThat(SmartMixEngine.score(SongFacts(0.0, 0.0, 0.0, 0.0, 0.0))).isWithin(1e-9).of(0.0)
    }

    @Test fun `what is not known is neither for nor against`() {
        val unknown = SmartMixEngine.score(SongFacts())
        assertThat(unknown).isGreaterThan(SmartMixEngine.score(SongFacts(listening = 0.1)))
        assertThat(unknown).isLessThan(SmartMixEngine.score(SongFacts(listening = 0.9)))
        assertThat(unknown).isWithin(1e-9).of(SmartMixEngine.score(SongFacts(genre = 0.5, preference = 0.5)))
    }

    @Test fun `today's dice are the same all day, others tomorrow, and never outweigh a clear difference`() {
        val song = FoundSong("Slowdive", "Alison", videoId = "v1")
        fun score(day: Long, facts: SongFacts = SongFacts()) = SmartMixEngine.candidate(song, facts, MixReason.BySeed("Slowdive"), day).score
        assertThat(score(1)).isEqualTo(score(1))
        assertThat(score(1)).isNotEqualTo(score(2))
        for (day in 1L..50L) {
            assertThat(score(day, SongFacts(relation = 1.0, listening = 1.0))).isGreaterThan(score(day + 1, SongFacts(relation = 0.2, listening = 0.2)))
        }
    }

    @Test fun `the best goes first, but one artist does not come back within eight songs`() {
        val songs = (1..12).flatMap { a -> (1..3).map { candidate("Artist $a", "Song $it", score = if (a == 1) 0.9 else 0.5) } }
        val played = play(songs, 24).map { it.song.artist }
        assertThat(played.first()).isEqualTo("Artist 1")
        played.windowed(9).forEach { assertThat(it).containsNoDuplicates() }
    }

    @Test fun `an artist's other bands count as the artist`() {
        val doom = ArtistFamily(ArtistKey.of("MF DOOM"), setOf(ArtistKey.of("MF DOOM"), ArtistKey.of("Madvillain")), fromMusicBrainz = true)
        val order = MixOrder()
        order.place(candidate("MF DOOM"), doom)
        val left = listOf(candidate("Madvillain", score = 0.9), candidate("Low", score = 0.1))
        assertThat(order.best(left)!!.song.artist).isEqualTo("Low")
    }

    @Test fun `one album does not follow itself, and songs without an album are not all of one`() {
        val order = MixOrder()
        val various = (1..30).map { candidate("Artist $it", score = 0.4) }
        assertThat(play(various, 30, order)).hasSize(30)

        val again = MixOrder()
        again.place(candidate("Low", "Words", album = "I Could Live in Hope"))
        (1..8).forEach { again.place(candidate("Other $it")) }
        val next = listOf(candidate("Low", "Fear", 0.9, "I Could Live in Hope"), candidate("Low", "Sunflower", 0.2, "Things We Lost in the Fire"))
        assertThat(again.best(next)!!.song.title).isEqualTo("Sunflower")
    }

    @Test fun `with too few artists the rules give way a step at a time, and the music goes on`() {
        val two = listOf("Low", "Slowdive").flatMap { a -> (1..5).map { candidate(a, "Song $it") } }
        val played = play(two, 10).map { it.song.artist }
        played.zipWithNext().dropLast(1).forEach { (a, b) -> assertThat(a).isNotEqualTo(b) }

        val one = (1..4).map { candidate("Low", "Song $it") }
        assertThat(play(one, 4).map { it.song.title }).containsNoDuplicates()
        assertThat(MixOrder().best(emptyList())).isNull()
    }

    @Test fun `an artist passed over waits behind the others`() {
        val order = MixOrder()
        order.passOver(ArtistKey.of("Low"))
        val left = listOf(candidate("Low", score = 0.55), candidate("Slowdive", score = 0.5))
        assertThat(order.best(left)!!.song.artist).isEqualTo("Slowdive")
    }
}
