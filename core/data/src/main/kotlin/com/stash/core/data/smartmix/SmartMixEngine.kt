package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.SongKey
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** What counts, and how much, when a mix chooses. First values of docs/SMART_MIX.md: guesses to adjust by listening. */
data class MixWeights(
    val relation: Double = 0.25,
    val genre: Double = 0.20,
    val listening: Double = 0.25,
    val preference: Double = 0.15,
    val discovery: Double = 0.10,
    val diversity: Double = 0.05,
)

/**
 * What is known about a song for one mix, each from 0 (against) to 1 (for). Null is "not known", which counts as the
 * middle: a song never heard, or without tags, is not a song disliked.
 */
data class SongFacts(
    /** How near the seed its artist or the song itself is. */
    val relation: Double? = null,
    /** How much of the mix's genres it carries. */
    val genre: Double? = null,
    /** What was done with it: played to the end and repeated, or skipped at once. */
    val listening: Double? = null,
    /** Liked, or by an artist or of a genre the listener keeps going back to. */
    val preference: Double? = null,
    /** How new it would be: never heard is 1, heard a few days ago 0. */
    val discovery: Double? = null,
)

/** Why a song is in a mix. Only what is known: a guess is never written as a fact. Kept with the mix: a name here stays. */
@Serializable
sealed interface MixReason {
    /** By an artist the mix started from. */
    @Serializable @SerialName("seed")
    data class BySeed(val artist: String) : MixReason

    /** By an artist near these seeds. */
    @Serializable @SerialName("near_artist")
    data class NearArtist(val seeds: List<String>) : MixReason

    /** Found next to this song. */
    @Serializable @SerialName("near_song")
    data class NearSong(val title: String) : MixReason

    /** Of this genre, which the seed, or the mix, is too. */
    @Serializable @SerialName("genre")
    data class SameGenre(val genre: String) : MixReason

    /** The listener liked it. */
    @Serializable @SerialName("liked")
    data object Liked : MixReason

    /** The listener has played it this many times. */
    @Serializable @SerialName("played")
    data class PlayedOften(val times: Int) : MixReason

    /** By an artist the listener plays or likes a lot. */
    @Serializable @SerialName("favourite")
    data class Favourite(val artist: String) : MixReason
}

/** A song that may enter a mix, with its marks. [score] is without the diversity share, which depends on what plays before it. */
class MixCandidate(val song: FoundSong, val facts: SongFacts, val reason: MixReason, val score: Double) {
    val songKey: String = SongKey.of(song.artist, song.title)
    val artistKey: String = ArtistKey.of(song.artist.primaryArtist())

    /** Every name in the song's credit. */
    val creditKeys: List<String> = ArtistKey.creditKeys(song.artist)

    /** Null when the album isn't known: songs without one are not all from the same album. */
    val albumKey: String? = song.album.trim().lowercase().ifEmpty { null }?.let { "$artistKey|$it" }

    val inLibrary: Boolean get() = song.track != null
}

/** Marks songs. Pure: what is known about them is the caller's business. */
object SmartMixEngine {
    /** What isn't known counts as this. */
    const val NEUTRAL = 0.5

    /** How far today's dice move a score, up or down: enough to change the order of songs that are about as good. */
    const val DAILY_SWING = 0.06

    fun score(facts: SongFacts, weights: MixWeights = MixWeights()): Double =
        weights.relation * (facts.relation ?: NEUTRAL) +
            weights.genre * (facts.genre ?: NEUTRAL) +
            weights.listening * (facts.listening ?: NEUTRAL) +
            weights.preference * (facts.preference ?: NEUTRAL) +
            weights.discovery * (facts.discovery ?: NEUTRAL)

    /**
     * [song] marked for a mix whose dice are [daySeed]: a radio's are the same all day and others tomorrow. [swing] is how
     * far they move it, and [lean] what the listener asking for less takes off ([Barred.lean]).
     */
    fun candidate(
        song: FoundSong,
        facts: SongFacts,
        reason: MixReason,
        daySeed: Long,
        weights: MixWeights = MixWeights(),
        swing: Double = DAILY_SWING,
        lean: Double = 0.0,
    ): MixCandidate {
        val dice = Random(daySeed xor SongKey.of(song.artist, song.title).hashCode().toLong()).nextDouble(-1.0, 1.0)
        return MixCandidate(song, facts, reason, score(facts, weights) + swing * dice + lean)
    }
}

/** How close together a mix may play the same thing. */
data class MixGaps(
    /** Songs between two by one artist. */
    val artist: Int,
    /** Songs between two by one family: Madvillain after Viktor Vaughn is MF DOOM twice. */
    val family: Int,
    /** Songs between two of one album. */
    val album: Int,
    /** At most [artistMax] songs by one artist among [WINDOW] in a row. */
    val artistMax: Int,
) {
    companion object {
        const val WINDOW = 30

        /** The rules a mix keeps, and what it gives up, a step at a time, when it has too few artists to keep them. */
        val STEPS = listOf(
            MixGaps(artist = 8, family = 4, album = 20, artistMax = 3),
            MixGaps(artist = 8, family = 4, album = 8, artistMax = 4),
            MixGaps(artist = 3, family = 1, album = 3, artistMax = WINDOW),
            MixGaps(artist = 1, family = 0, album = 0, artistMax = WINDOW),
            MixGaps(artist = 0, family = 0, album = 0, artistMax = WINDOW),
        )
    }
}

/**
 * Puts candidates in the order they play: at each place the best one the [MixGaps] allow there. It remembers what it
 * placed, so a station can go on with it batch after batch.
 */
class MixOrder(private val weights: MixWeights = MixWeights()) {
    private class Placed(val artistKey: String, val albumKey: String?, val family: ArtistFamily)

    private val recent = ArrayDeque<Placed>() // the newest last
    private val uses = HashMap<String, Int>()

    /**
     * The best of [from] for the next place, by the rules of [step] (an index of [MixGaps.STEPS]); null when they allow
     * none. It isn't placed until [place] says so.
     */
    fun best(from: Collection<MixCandidate>, step: Int): MixCandidate? {
        val gaps = MixGaps.STEPS[step]
        val artists = recent.takeLast(gaps.artist).mapTo(HashSet()) { it.artistKey }
        val families = recent.takeLast(gaps.family).map { it.family }
        val albums = recent.takeLast(gaps.album).mapNotNullTo(HashSet()) { it.albumKey }
        val often = recent.groupingBy { it.artistKey }.eachCount().filterValues { it >= gaps.artistMax }.keys
        return from.filter { c ->
            c.artistKey !in artists && c.artistKey !in often && (c.albumKey == null || c.albumKey !in albums) &&
                families.none { it.hasAny(c.creditKeys) }
        }.maxWithOrNull(compareBy<MixCandidate> { value(it) }.thenBy { it.songKey })
    }

    /** The best of [from] for the next place, giving up as few rules as it takes; null only when [from] is empty. */
    fun best(from: Collection<MixCandidate>): MixCandidate? = MixGaps.STEPS.indices.firstNotNullOfOrNull { best(from, it) }

    /** The candidate's score with its diversity share: an artist the mix hasn't used yet goes first. */
    private fun value(c: MixCandidate): Double {
        val times = uses[c.artistKey] ?: 0
        return c.score + weights.diversity / (1 + times) - REPEATED * times
    }

    /** [c] plays next. [family]: its artist's other names and bands, when known. */
    fun place(c: MixCandidate, family: ArtistFamily = ArtistFamily.byName(c.song.artist)) {
        recent += Placed(c.artistKey, c.albumKey, family)
        while (recent.size >= MixGaps.WINDOW) recent.removeFirst()
        uses.merge(c.artistKey, 1, Int::plus)
    }

    /** Puts an artist behind the others, as if two more of its songs had played: one was skipped at once. */
    fun passOver(artistKey: String) {
        uses.merge(artistKey, 2, Int::plus)
    }

    private companion object {
        /** What each song an artist already has in the mix takes off its next one. */
        const val REPEATED = 0.03
    }
}
