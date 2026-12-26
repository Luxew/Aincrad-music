package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.mix.MixGenerator.DiscoveryCandidate
import com.stash.core.data.mix.v2.MixFit
import com.stash.core.data.mix.v2.MixPicks
import com.stash.core.data.mix.v2.MixPool
import com.stash.core.data.mix.v2.Word
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.DailyShuffle
import com.stash.core.data.recs.SongKey
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Songs to look for that the listener doesn't have, for Daily Discover and the Mix Builder's mixes. It names them; finding
 * the one that plays is the discovery queue's work.
 */
interface NewSongs {
    /** Whether any of the places it asks is switched on. */
    suspend fun canLook(): Boolean

    /** Songs by artists near [artists]. */
    suspend fun nearArtists(artists: List<String>): List<DiscoveryCandidate>

    /** Songs near [songs], each an artist and a title. */
    suspend fun nearSongs(songs: List<Pair<String, String>>): List<DiscoveryCandidate>

    /** Songs that are everything [picks] ask for, best first. Fewer, or none, before one that isn't. */
    suspend fun fitting(picks: MixPicks): MixPool.Built

    companion object {
        /** Finds nothing: for workers built by hand in tests. */
        val NONE: NewSongs = object : NewSongs {
            override suspend fun canLook() = false
            override suspend fun nearArtists(artists: List<String>) = emptyList<DiscoveryCandidate>()
            override suspend fun nearSongs(songs: List<Pair<String, String>>) = emptyList<DiscoveryCandidate>()
            override suspend fun fitting(picks: MixPicks) = MixPool.Built(emptyList(), 0)
        }
    }
}

/**
 * [NewSongs] from the places the mixes and radios already ask.
 *
 * - **Near an artist or a song**: every [CandidateProvider].
 * - **By genre, mood and years**: the songs people tagged with all of them ([TagSource]). A mix by genre alone still finds
 *   songs when neither place answers: by artists that two or more of the listener's artists of that genre lead to.
 *
 * What the listener doesn't want recommended is left out here, before anything is looked up or downloaded.
 */
@Singleton
class SourceNewSongs @Inject constructor(
    providers: Set<@JvmSuppressWildcards CandidateProvider>,
    tagSources: Set<@JvmSuppressWildcards TagSource>,
    private val library: MixLibrary,
    private val limits: MixLimits,
    private val switches: SourceSwitches,
) : NewSongs {

    private val providers = providers.sortedBy { it.source }

    /** ListenBrainz before MusicBrainz: it knows what people play. */
    private val tagSources = tagSources.sortedBy { it.source }

    /** Test seam: the day. */
    internal var today: () -> LocalDate = { LocalDate.now() }

    /** A page at a time from each of a few artists: this runs in the background and is in no hurry. */
    private val pace = Semaphore(PARALLEL)

    override suspend fun canLook(): Boolean = ASKED.any { switches.on(it) }

    private suspend fun <T> ask(question: suspend () -> List<T>): List<T> = pace.withPermit { inTime(WAIT_MS, question) }.orEmpty()

    private suspend fun near(artist: String): List<RelatedArtist> =
        providers.flatMap { p -> ask { p.relatedArtists(SeedArtist(artist), RadioDepth.MIXED) } }
            .sortedByDescending { it.closeness }
            .distinctBy { ArtistKey.of(it.name) }

    private suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = providers.flatMap { p -> ask { p.songsBy(artist) } }

    private fun Barred.keeps(artist: String, title: String): Boolean = !hasArtist(artist) && !has(SongKey.of(artist, title), null)

    override suspend fun nearArtists(artists: List<String>): List<DiscoveryCandidate> = coroutineScope {
        val seeds = artists.map { it.primaryArtist() }.distinctBy { ArtistKey.of(it) }.take(MAX_SEEDS)
        val barred = limits.read()
        val seedKeys = seeds.mapTo(HashSet()) { ArtistKey.of(it) }
        // Each day other artists of the many that are near: the nearest still come up more often.
        val dice = Random(DailyShuffle.seed(DailyShuffle.stationKey(seeds), today()))
        val taken = HashSet(seedKeys)
        val chosen = seeds.map { s -> async { s to near(s) } }.awaitAll().flatMap { (seed, found) ->
            found.filterNot { barred.hasArtist(it.name) }
                .map { it to it.closeness * dice.nextDouble(DICE_FROM, 1.0) * barred.share(ArtistKey.of(it.name)) }
                .sortedByDescending { it.second }
                .map { it.first }
                .filter { taken.add(ArtistKey.of(it.name)) }
                .take(ARTISTS_A_SEED)
                .map { seed to it }
        }
        val lists = chosen.map { (seed, artist) ->
            async {
                songsBy(artist).filter { barred.keeps(it.artist, it.title) }.take(SONGS_AN_ARTIST)
                    .map { DiscoveryCandidate(it.artist, it.title, seed) }
            }
        }.awaitAll()
        MixPool.turns(lists).distinctBy { SongKey.of(it.artist, it.title) }
    }

    override suspend fun nearSongs(songs: List<Pair<String, String>>): List<DiscoveryCandidate> = coroutineScope {
        val barred = limits.read()
        val lists = songs.take(MAX_SEEDS).map { (artist, title) ->
            async {
                neighbours(artist, title).filter { barred.keeps(it.artist, it.title) }.take(SONGS_A_SONG)
                    .map { DiscoveryCandidate(it.artist, it.title, "$artist - $title") }
            }
        }.awaitAll()
        MixPool.turns(lists).distinctBy { SongKey.of(it.artist, it.title) }
    }

    private suspend fun neighbours(artist: String, title: String): List<FoundSong> =
        providers.flatMap { p -> ask { p.relatedSongs(SeedSong(title, artist)) } }

    override suspend fun fitting(picks: MixPicks): MixPool.Built {
        if (!picks.blend || picks.genres.size < 2) return one(picks)
        // Two genres in turns: each is its own small mix.
        val parts = picks.genres.map { one(picks.copy(genres = listOf(it), blend = false)) }
        return MixPool.Built(MixPool.turns(parts.map { it.songs }).distinctBy { SongKey.of(it.artist, it.title) }, parts.sumOf { it.looked })
    }

    private suspend fun one(picks: MixPicks): MixPool.Built {
        val barred = limits.read()
        val beside = beside(picks)
        val words = picks.words
        if (words.isEmpty()) {
            // "Sounds like" alone, or years alone: the songs next to the ones picked. Nothing says when they came out.
            val songs = if (picks.years == null) beside.values.map { (s, near) -> MixPool.Song(s.artist, s.title, fit = near, near = near) } else emptyList()
            return MixPool.Built(songs.filter { barred.keeps(it.artist, it.title) }.sortedByDescending { it.fit }, songs.size)
        }
        val genres = words.filterNot { it.isMood }
        val tagged = taggedWith(genres, words.filter { it.isMood }, picks.years)
        val gates = genres.ifEmpty { words }
        val besideArtists = beside.values.groupBy({ ArtistKey.of(it.first.artist) }, { it.second }).mapValues { (_, n) -> n.max() }

        val fitting = tagged.orEmpty().mapNotNull { s ->
            if (picks.years != null && (s.year == null || s.year !in picks.years)) return@mapNotNull null
            val read = MixFit.tagsOf(s.tags, s.artistTags)
            val fit = MixFit.fit(read, gates)
            if (fit <= 0f || !barred.keeps(s.artist, s.title)) return@mapNotNull null
            val mood = if (genres.isEmpty()) 1f else words.filter { it.isMood }.maxOfOrNull { if (MixFit.carry(read, it) > 0f) 1f else 0f } ?: 0f
            val near = beside[SongKey.of(s.artist, s.title)]?.second ?: ((besideArtists[ArtistKey.of(s.artist)] ?: 0f) / 2)
            MixPool.Song(
                s.artist, s.title, year = s.year, own = s.tags.size >= MixFit.OWN_TAGS, mood = mood, near = near,
                fit = fit + MixPool.MOOD_RANK * mood + MixPool.NEAR_RANK * near + MixPool.KNOWN * (s.known ?: 0.0).toFloat(),
            )
        }.sortedByDescending { it.fit }.distinctBy { SongKey.of(it.artist, it.title) }

        // No place that knows tags answered, and nothing but tags says a mood or a year.
        if (tagged != null || genres.isEmpty() || picks.years != null) return MixPool.Built(fitting, tagged.orEmpty().size)
        val led = ledTo(genres, barred)
        return MixPool.Built(led, led.size)
    }

    /** The songs next to the ones the mix should sound like, by song key, with how near they are. */
    private suspend fun beside(picks: MixPicks): Map<String, Pair<FoundSong, Float>> = coroutineScope {
        val theirs = picks.seeds.mapTo(HashSet()) { SongKey.of(it.artist, it.title) }
        val out = LinkedHashMap<String, Pair<FoundSong, Float>>()
        picks.seeds.map { s -> async { neighbours(s.artist, s.title) } }.awaitAll().flatten().forEach { song ->
            val key = SongKey.of(song.artist, song.title)
            if (key in theirs) return@forEach
            val near = (song.closeness ?: SmartMixEngine.NEUTRAL).toFloat() / picks.seeds.size
            out[key] = song to near + (out[key]?.second ?: 0f)
        }
        out
    }

    /**
     * Songs tagged with every genre, and first the ones that also carry the mood; null when no place answered. The second
     * place is asked only when the first has few.
     */
    private suspend fun taggedWith(genres: List<Word>, moods: List<Word>, years: IntRange?): List<TaggedSong>? {
        val base = genres.map { it.says.first() }
        val asked = moods.flatMap { it.says.take(MOOD_TAGS) }.map { base + it } + listOfNotNull(base.takeIf { it.isNotEmpty() })
        var answered = false
        val out = LinkedHashMap<String, TaggedSong>()
        for (source in tagSources) {
            for (tags in asked) {
                val songs = source.tagged(tags, years) ?: break // It isn't answering: the next question would wait for nothing.
                answered = true
                songs.forEach { out.putIfAbsent(SongKey.of(it.artist, it.title), it) }
            }
            if (out.size >= ENOUGH) break
        }
        return out.values.toList().takeIf { answered }
    }

    /**
     * Songs by the artists that at least [LEAD] of the listener's artists of [genres] lead to. No one says these songs are
     * of the genre, only that people who play it play them.
     */
    private suspend fun ledTo(genres: List<Word>, barred: Barred): List<MixPool.Song> = coroutineScope {
        val names = genres.map { GenreNormalizer.canonical(it.label) ?: it.label.lowercase() }
        val shelf = library.read(onPhoneOnly = false)
        val every = names.map { shelf.artistsOf(it).toSet() }.reduce(Set<String>::intersect)
        val played = shelf.favourites(Int.MAX_VALUE).map { it.first }.filter { it in every }
        val mine = (played + (every - played.toSet()).sorted()).take(MAX_SEEDS)
        if (mine.size < LEAD) return@coroutineScope emptyList()
        val votes = mine.map { async { near(it) } }.awaitAll().flatten().groupBy { ArtistKey.of(it.name) }
        val chosen = votes.values.filter { it.size >= LEAD && !barred.hasArtist(it.first().name) }
            .sortedByDescending { same -> same.sumOf { it.closeness } }.take(MAX_LED)
        val lists = chosen.map { same ->
            async {
                val artist = same.firstOrNull { it.browseId != null } ?: same.first()
                songsBy(artist).filter { barred.keeps(it.artist, it.title) }.take(SONGS_AN_ARTIST)
                    .map { MixPool.Song(it.artist, it.title, fit = same.size.toFloat() / mine.size, own = false) }
            }
        }.awaitAll()
        MixPool.turns(lists).distinctBy { SongKey.of(it.artist, it.title) }
    }

    private companion object {
        /** The places it asks. */
        val ASKED = listOf(OutsideSource.YOUTUBE_MUSIC, OutsideSource.LISTENBRAINZ, OutsideSource.MUSICBRAINZ)

        const val PARALLEL = 3
        const val WAIT_MS = 15_000L
        const val MAX_SEEDS = 8

        /** With [MAX_SEEDS] seeds, three days of Daily Discover: what is found is kept in the queue. */
        const val ARTISTS_A_SEED = 5
        const val SONGS_AN_ARTIST = 3
        const val SONGS_A_SONG = 10
        const val DICE_FROM = 0.4

        const val MOOD_TAGS = 2

        /** Songs enough for a mix and a few refreshes of it. */
        const val ENOUGH = MixPool.WANT
        const val LEAD = 2
        const val MAX_LED = 20
    }
}
