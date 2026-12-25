package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.db.dao.RecsHistoryDao
import com.stash.core.data.db.dao.SongPlays
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.library.duplicates.DuplicateRules
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.Freshness
import com.stash.core.data.recs.SongKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.random.Random

/** A mix just made: what it plays, in order, and the best of what it left out. */
class BuiltMix(val params: MixParams, val chosen: List<MixCandidate>, val spare: List<MixCandidate>)

/**
 * Makes the mixes that are kept ([MixKind]), docs/SMART_MIX.md:
 *
 * - **My Taste**: what the listener likes and has played most, over all their history. Nothing new.
 * - **Weekly Mix**: the last seven days' artists and songs, and what is near them. In a week with few plays it looks further
 *   back, and says how far.
 * - **Discover Mix**: songs hardly heard, or not at all, by and near the artists the listener plays most.
 * - **Genre Mix**: songs known to be of one genre, by their own tags or their artist's. Never by a likeness of names.
 *
 * Each comes out of the library alone when no source answers, and with [onPhone][make] only of songs that need no
 * connection.
 */
@Singleton
class SmartMixBuilder @Inject constructor(
    private val library: MixLibrary,
    private val radio: SmartRadioEngine,
    private val history: RecsHistoryDao,
    private val freshness: Freshness,
    private val limits: MixLimits,
    providers: Set<@JvmSuppressWildcards CandidateProvider>,
) {
    private val providers = providers.sortedBy { it.source }

    /** Test seams: the clock and where its days start. */
    internal var now: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = ZoneId::systemDefault

    /** Null when there is too little to make it from: a mix of three songs is no mix. */
    suspend fun make(key: MixKey, dice: Long, onPhone: Boolean): BuiltMix? = withContext(Dispatchers.Default) {
        when (key.kind) {
            MixKind.MY_TASTE -> myTaste(dice, onPhone)
            MixKind.WEEKLY -> weekly(dice, onPhone)
            MixKind.DISCOVER -> discover(dice, onPhone)
            MixKind.GENRE -> genre(key.genre.orEmpty(), dice, onPhone)
        }?.takeIf { it.chosen.size >= MIN_SONGS }
    }

    private suspend fun myTaste(dice: Long, onPhone: Boolean): BuiltMix? {
        val shelf = library.read(onPhone)
        val most = shelf.all.maxOfOrNull { it.row.playCount } ?: return null
        /** Over all their history, where [LibraryShelf.played] fades within months. */
        fun ever(song: LibrarySong) = if (most == 0) 0.0 else ln1p(song.row.playCount.toDouble()) / ln1p(most.toDouble())
        val loved = shelf.all.filter { DuplicateRules.isLiked(it.row) || it.row.playCount >= OFTEN }
        // Enough of them, and it is only these; else songs by the artists they are by and by the ones played most.
        val near = if (loved.size >= SIZE) emptyList() else {
            val artists = (loved.map { it.row.artist.primaryArtist() } + shelf.favourites(MANY_ARTISTS).map { it.first }).distinctBy(ArtistKey::of)
            artists.flatMap { shelf.songsBy(it) }.distinctBy { it.songKey } - loved.toSet()
        }
        val from = draw(loved, POOL, dice) { (if (DuplicateRules.isLiked(it.row)) 1.0 else 0.0) + ever(it) } + draw(near, POOL, dice) { 0.1 + ever(it) }
        val marks = library.marks(shelf, from)
        val candidates = from.map { song ->
            val m = marks.getValue(song.row.id)
            val liked = DuplicateRules.isLiked(song.row)
            val facts = SongFacts(
                listening = listOfNotNull(0.5 + ever(song) / 2, m.listening).average(),
                preference = shelf.preference(song.row.artist, m.genres, liked),
                discovery = m.discovery,
            )
            val reason = when {
                liked -> MixReason.Liked
                song.row.playCount >= OFTEN -> MixReason.PlayedOften(song.row.playCount)
                else -> MixReason.Favourite(song.row.artist.primaryArtist())
            }
            SmartMixEngine.candidate(song.found(), facts, reason, dice, MY_TASTE, WEEKLY_SWING)
        }
        return arrange(MixParams(onPhone = onPhone), candidates, emptyList(), 1.0, MY_TASTE, emptyMap())
    }

    private suspend fun weekly(dice: Long, onPhone: Boolean): BuiltMix? {
        val at = now()
        val today = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate()
        val barred = limits.read()
        // The last seven days, today's included; in a quiet week, the last fourteen or thirty.
        val (from, plays) = WINDOWS.firstNotNullOfOrNull { days ->
            val from = today.minusDays(days - 1)
            val plays = history.playsBetween(from.atStartOfDay(zone()).toInstant().toEpochMilli(), at)
                .filterNot { barred.has(SongKey.of(it.artist, it.title), it.videoId) }
            (from to plays).takeIf { plays.sumOf { it.plays } >= MIN_PLAYS && plays.distinctBy { it.artistKey }.size >= MIN_ARTISTS }
        } ?: return null
        val artists = plays.groupBy { it.artistKey }.values
            .sortedWith(compareByDescending<List<SongPlays>> { a -> a.sumOf { it.plays } }.thenBy { it.first().artistKey })
            .take(WEEK_ARTISTS).map { it.first().artist.primaryArtist() }
        val songs = plays.groupBy { it.artistKey }.values.flatMap { it.take(2) }.sortedByDescending { it.plays }.take(WEEK_SONGS)
        val seed = RadioSeed.Many(
            songs = songs.map { RadioSeed.Song(it.title, it.artist, it.videoId) },
            artists = artists.map { RadioSeed.Artist(it) },
            label = MixKey(MixKind.WEEKLY).name,
        )
        val params = MixParams(from = from.toString(), to = today.toString(), seeds = artists, onPhone = onPhone)
        val rules = StationRules(dice = dice, replaysSeeds = true, seedEvery = WEEK_SEED_EVERY, ownShare = WEEK_OWN)
        return radio.mix(seed, RadioDepth.MIXED, onPhone, SIZE, SPARE, rules).let { (chosen, spare) -> BuiltMix(params, chosen, spare) }
    }

    private val SongPlays.artistKey: String get() = ArtistKey.of(artist.primaryArtist())

    private suspend fun discover(dice: Long, onPhone: Boolean): BuiltMix? {
        val shelf = library.read(onPhone)
        // Not the same few artists each day: some of the ones played most, those more often than the rest.
        val artists = draw(shelf.favourites(MANY_ARTISTS), DISCOVER_ARTISTS, dice) { it.second }.map { it.first }.ifEmpty { return null }
        val seed = RadioSeed.Many(songs = emptyList(), artists = artists.map { RadioSeed.Artist(it) }, label = MixKey(MixKind.DISCOVER).name)
        val rules = StationRules(
            dice = dice,
            ownShare = DISCOVER_OWN,
            weights = DISCOVER,
            takes = { song, marks -> song.row.playCount <= HARDLY || marks.discovery >= 1.0 },
        )
        return radio.mix(seed, RadioDepth.MIXED, onPhone, SIZE, SPARE, rules)
            .let { (chosen, spare) -> BuiltMix(MixParams(seeds = artists, onPhone = onPhone), chosen, spare) }
    }

    private suspend fun genre(genre: String, dice: Long, onPhone: Boolean): BuiltMix? {
        val shelf = library.read(onPhone)
        val marks = library.marks(shelf, shelf.all.toList())
        fun Map<String, Double>.fits() = (this[genre] ?: 0.0).takeIf { it >= LibraryShelf.GENRE_FITS }
        fun facts(fits: Double, artist: String, genres: Map<String, Double>, liked: Boolean, m: LibraryMarks?) = SongFacts(
            genre = fits,
            listening = m?.listening,
            preference = shelf.preference(artist, genres, liked),
            discovery = m?.discovery ?: 1.0,
        )
        val mine = shelf.all.mapNotNull { song ->
            val m = marks.getValue(song.row.id)
            val fits = m.genres.fits() ?: return@mapNotNull null
            val facts = facts(fits, song.row.artist, m.genres, DuplicateRules.isLiked(song.row), m)
            SmartMixEngine.candidate(song.found(), facts, MixReason.SameGenre(genre), dice, GENRE, WEEKLY_SWING)
        }
        // New songs only by artists whose genre is known: a source's word that two artists are near is not a genre.
        val artists = mine.map { it.song.artist.primaryArtist() }.distinctBy(ArtistKey::of).filter { shelf.genresOf(it).fits() != null }
        val asked = if (onPhone) emptyList() else draw(artists, GENRE_ARTISTS, dice) { shelf.preference(it, emptyMap(), false) ?: 0.3 }
        val new = coroutineScope {
            asked.map { name -> async { name to providers.map { p -> async { inTime(WAIT_MS) { p.songsBy(RelatedArtist(name, 1.0)) }.orEmpty() } }.awaitAll().flatten() } }.awaitAll()
        }.flatMap { (name, songs) ->
            val genres = shelf.genresOf(name)
            val key = ArtistKey.of(name)
            songs.filter { it.videoId != null && ArtistKey.of(it.artist.primaryArtist()) == key && shelf.find(it.artist, it.title) == null }.map { song ->
                val facts = facts(genres.fits() ?: LibraryShelf.GENRE_FITS, song.artist, genres, liked = false, m = null)
                SmartMixEngine.candidate(song, facts, MixReason.SameGenre(genre), dice, GENRE, WEEKLY_SWING)
            }
        }
        return arrange(MixParams(onPhone = onPhone), mine, new, GENRE_OWN, GENRE, freshness.heard())
    }

    /**
     * The genres worth a mix, the ones played most first: each with enough songs by enough artists, and none that is
     * another one again ("rock" next to "indie rock").
     */
    suspend fun genres(onPhone: Boolean): List<String> = withContext(Dispatchers.Default) {
        val shelf = library.read(onPhone)
        val picked = ArrayList<String>()
        for (g in shelf.genresPlayed()) {
            if (picked.size == GENRE_MIXES) break
            if (picked.any { GenreNormalizer.isCoveredBy(it, g) || GenreNormalizer.isCoveredBy(g, it) }) continue
            val theirs = shelf.artistsOf(g)
            if (theirs.size >= MIN_GENRE_ARTISTS && theirs.sumOf { shelf.songsBy(it).size } >= MIN_GENRE_SONGS) picked += g
        }
        picked
    }

    /** Puts [mine] and [new] in order, [ownShare] of them the listener's, and what was [heard] lately only if nothing else is left. */
    private suspend fun arrange(
        params: MixParams,
        mine: List<MixCandidate>,
        new: List<MixCandidate>,
        ownShare: Double,
        weights: MixWeights,
        heard: Map<String, Long>,
    ): BuiltMix {
        val barred = limits.read()
        val left = (mine + new).filter { it !in barred }.distinctBy { it.songKey }.toMutableSet()
        val order = MixOrder(weights)
        val chosen = ArrayList<MixCandidate>(SIZE)
        while (chosen.size < SIZE && left.isNotEmpty()) {
            val (old, fresh) = left.partition { it.songKey in heard }
            val (own, others) = fresh.partition { it.inLibrary }
            val ownTurn = chosen.count { it.inLibrary } < ownShare * (chosen.size + 1)
            val next = (if (ownTurn) listOf(own, others) else listOf(others, own)).firstNotNullOfOrNull { order.best(it, 0) ?: order.best(it, 1) }
                ?: order.best(fresh) ?: order.best(old.sortedBy { heard[it.songKey] ?: 0L }.take(SIZE)) ?: break
            order.place(next)
            chosen += next
            left -= next
        }
        return BuiltMix(params, chosen, left.sortedByDescending { it.score }.take(SPARE))
    }

    /** [count] of [from], drawn by [weight]: the heavier come up more often, but not the same ones every time. */
    private fun <T> draw(from: List<T>, count: Int, dice: Long, weight: (T) -> Double): List<T> {
        if (from.size <= count) return from
        val random = Random(dice)
        return from.map { it to ln(random.nextDouble().coerceAtLeast(Double.MIN_VALUE)) / weight(it).coerceAtLeast(0.001) }
            .sortedByDescending { it.second }.take(count).map { it.first }
    }

    companion object {
        const val SIZE = 40
        private const val SPARE = 40

        /** Fewer songs than this is no mix. */
        const val MIN_SONGS = 10

        private const val WAIT_MS = 6_000L

        /** Played this many times, a song is one of the listener's; this many, it is hardly known. */
        private const val OFTEN = 3
        private const val HARDLY = 1

        private const val POOL = 300
        private const val MANY_ARTISTS = 24

        /** A mix that lasts a week moves more from one to the next than a station does from one day to the next. */
        private const val WEEKLY_SWING = 0.12

        private val WINDOWS = listOf(7L, 14L, 30L)
        private const val MIN_PLAYS = 10
        private const val MIN_ARTISTS = 3
        private const val WEEK_ARTISTS = 6
        private const val WEEK_SONGS = 8
        private const val WEEK_SEED_EVERY = 4
        private const val WEEK_OWN = 0.6

        private const val DISCOVER_ARTISTS = 6
        private const val DISCOVER_OWN = 0.3

        private const val GENRE_ARTISTS = 8
        private const val GENRE_OWN = 0.75
        private const val GENRE_MIXES = 3
        private const val MIN_GENRE_ARTISTS = 4
        private const val MIN_GENRE_SONGS = 15

        private val MY_TASTE = MixWeights(relation = 0.0, genre = 0.0, listening = 0.40, preference = 0.35, discovery = 0.15, diversity = 0.10)
        private val DISCOVER = MixWeights(relation = 0.25, genre = 0.20, listening = 0.10, preference = 0.15, discovery = 0.25, diversity = 0.05)
        private val GENRE = MixWeights(relation = 0.0, genre = 0.30, listening = 0.20, preference = 0.25, discovery = 0.15, diversity = 0.10)
    }
}
