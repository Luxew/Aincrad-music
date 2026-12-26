package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.db.dao.RecsHistoryDao
import com.stash.core.data.db.dao.SongPlays
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.library.duplicates.DuplicateRules
import com.stash.core.data.prefs.MixLeaningPreference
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

/** A mix just made: what it plays, in order, the best of what it left out, and what its sources named and can't play here. */
class BuiltMix(
    val params: MixParams,
    val chosen: List<MixCandidate>,
    val spare: List<MixCandidate>,
    val suggested: List<MixCandidate> = emptyList(),
)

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
 * connection. All but My Taste go as far from what the listener knows as they chose ([MixLeaningPreference]), and none has
 * what they said no to ([MixLimits]).
 */
@Singleton
class SmartMixBuilder @Inject constructor(
    private val library: MixLibrary,
    private val radio: SmartRadioEngine,
    private val history: RecsHistoryDao,
    private val freshness: Freshness,
    private val limits: MixLimits,
    private val leanings: MixLeaningPreference,
    providers: Set<@JvmSuppressWildcards CandidateProvider>,
) {
    private val providers = providers.sortedBy { it.source }

    /** Test seams: the clock and where its days start. */
    internal var now: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = ZoneId::systemDefault

    /** Null when there is too little to make it from: a mix of three songs is no mix. */
    suspend fun make(key: MixKey, dice: Long, onPhone: Boolean): BuiltMix? = withContext(Dispatchers.Default) {
        val barred = limits.read()
        val leaning = leanings.current(key.kind)
        when (key.kind) {
            MixKind.MY_TASTE -> myTaste(dice, onPhone, barred)
            MixKind.WEEKLY -> weekly(dice, onPhone, barred, leaning)
            MixKind.DISCOVER -> discover(dice, onPhone, barred, leaning)
            MixKind.GENRE -> genre(key.genre.orEmpty(), dice, onPhone, barred, leaning)
        }?.takeIf { it.chosen.size >= MIN_SONGS }
    }

    private fun MixLeaning.depth(): RadioDepth = when (this) {
        MixLeaning.FAMILIAR -> RadioDepth.CLOSE
        MixLeaning.BALANCED -> RadioDepth.MIXED
        MixLeaning.VARIED -> RadioDepth.FAR
    }

    /** Of the songs a mix is free to choose, how many are the listener's own. */
    private fun MixLeaning.own(familiar: Double, balanced: Double, varied: Double): Double = when (this) {
        MixLeaning.FAMILIAR -> familiar
        MixLeaning.BALANCED -> balanced
        MixLeaning.VARIED -> varied
    }

    private suspend fun myTaste(dice: Long, onPhone: Boolean, barred: Barred): BuiltMix? {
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
            SmartMixEngine.candidate(song.found(), facts, reason, dice, MY_TASTE, WEEKLY_SWING, barred.lean(song.row.artist, m.genres))
        }
        return arrange(MixParams(onPhone = onPhone), candidates, emptyList(), 1.0, MY_TASTE, emptyMap(), barred)
    }

    private suspend fun weekly(dice: Long, onPhone: Boolean, barred: Barred, leaning: MixLeaning): BuiltMix? {
        val at = now()
        val today = Instant.ofEpochMilli(at).atZone(zone()).toLocalDate()
        // The last seven days, today's included; in a quiet week, the last fourteen or thirty.
        val (from, plays) = WINDOWS.firstNotNullOfOrNull { days ->
            val from = today.minusDays(days - 1)
            val plays = history.playsBetween(from.atStartOfDay(zone()).toInstant().toEpochMilli(), at)
                .filterNot { barred.has(SongKey.of(it.artist, it.title), it.videoId) || barred.hasArtist(it.artist) }
            (from to plays).takeIf { plays.sumOf { it.plays } >= MIN_PLAYS && plays.distinctBy { it.artistKey }.size >= MIN_ARTISTS }
        } ?: return null
        val artists = plays.groupBy { it.artistKey }.values
            .sortedWith(compareByDescending<List<SongPlays>> { a -> a.sumOf { it.plays } * barred.share(a.first().artistKey) }.thenBy { it.first().artistKey })
            .take(WEEK_ARTISTS).map { it.first().artist.primaryArtist() }
        val songs = plays.groupBy { it.artistKey }.values.flatMap { it.take(2) }.sortedByDescending { it.plays }.take(WEEK_SONGS)
        val seed = RadioSeed.Many(
            songs = songs.map { RadioSeed.Song(it.title, it.artist, it.videoId) },
            artists = artists.map { RadioSeed.Artist(it) },
            label = MixKey(MixKind.WEEKLY).name,
        )
        val params = MixParams(from = from.toString(), to = today.toString(), seeds = artists, onPhone = onPhone, leaning = leaning)
        val rules = StationRules(dice = dice, replaysSeeds = true, seedEvery = WEEK_SEED_EVERY, ownShare = leaning.own(0.85, 0.6, 0.35))
        return fromStation(params, seed, leaning, rules)
    }

    private suspend fun fromStation(params: MixParams, seed: RadioSeed, leaning: MixLeaning, rules: StationRules): BuiltMix =
        radio.mix(seed, leaning.depth(), params.onPhone, SIZE, SPARE, IDEAS, rules).let { BuiltMix(params, it.chosen, it.spare, it.suggested) }

    private val SongPlays.artistKey: String get() = ArtistKey.of(artist.primaryArtist())

    private suspend fun discover(dice: Long, onPhone: Boolean, barred: Barred, leaning: MixLeaning): BuiltMix? {
        val shelf = library.read(onPhone)
        // Not the same few artists each day: some of the ones played most, those more often than the rest.
        val liked = shelf.favourites(MANY_ARTISTS).map { (name, taste) -> name to taste * barred.share(ArtistKey.of(name)) }.filter { it.second > 0 }
        val artists = draw(liked, DISCOVER_ARTISTS, dice) { it.second }.map { it.first }.ifEmpty { return null }
        val seed = RadioSeed.Many(songs = emptyList(), artists = artists.map { RadioSeed.Artist(it) }, label = MixKey(MixKind.DISCOVER).name)
        val rules = StationRules(
            dice = dice,
            ownShare = leaning.own(0.5, 0.3, 0.1),
            weights = DISCOVER,
            takes = { song, marks -> song.row.playCount <= HARDLY || marks.discovery >= 1.0 },
        )
        return fromStation(MixParams(seeds = artists, onPhone = onPhone, leaning = leaning), seed, leaning, rules)
    }

    private suspend fun genre(genre: String, dice: Long, onPhone: Boolean, barred: Barred, leaning: MixLeaning): BuiltMix? {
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
            SmartMixEngine.candidate(song.found(), facts, MixReason.SameGenre(genre), dice, GENRE, WEEKLY_SWING, barred.lean(song.row.artist, m.genres))
        }
        // New songs only by artists whose genre is known: a source's word that two artists are near is not a genre.
        val artists = mine.map { it.song.artist.primaryArtist() }.distinctBy(ArtistKey::of).filter { shelf.genresOf(it).fits() != null }
        val wanted = artists.filter { barred.share(ArtistKey.of(it)) > 0 }
        val asked = draw(wanted, GENRE_ARTISTS, dice) { (shelf.preference(it, emptyMap(), false) ?: 0.3) * barred.share(ArtistKey.of(it)) }
        val new = coroutineScope {
            asked.map { name -> async { name to providers.map { p -> async { inTime(WAIT_MS) { p.songsBy(RelatedArtist(name, 1.0)) }.orEmpty() } }.awaitAll().flatten() } }.awaitAll()
        }.flatMap { (name, songs) ->
            val genres = shelf.genresOf(name)
            val key = ArtistKey.of(name)
            songs.filter { it.videoId != null && ArtistKey.of(it.artist.primaryArtist()) == key && shelf.find(it.artist, it.title) == null }.map { song ->
                val facts = facts(genres.fits() ?: LibraryShelf.GENRE_FITS, song.artist, genres, liked = false, m = null)
                SmartMixEngine.candidate(song, facts, MixReason.SameGenre(genre), dice, GENRE, WEEKLY_SWING, barred.lean(song.artist, genres))
            }
        }
        val heard = freshness.heard()
        // With the phone's songs alone, the new ones are ideas.
        val ideas = if (!onPhone) emptyList() else {
            new.filter { it !in barred && it.songKey !in heard }.sortedByDescending { it.score }.distinctBy { it.artistKey }.take(IDEAS)
        }
        val params = MixParams(onPhone = onPhone, leaning = leaning)
        return arrange(params, mine, if (onPhone) emptyList() else new, leaning.own(0.95, 0.75, 0.5), GENRE, heard, barred, ideas)
    }

    /**
     * The genres worth a mix, the ones played most first: each with enough songs by enough artists, none the listener asked
     * for less of, and none that is another one again ("rock" next to "indie rock").
     */
    suspend fun genres(onPhone: Boolean): List<String> = withContext(Dispatchers.Default) {
        val shelf = library.read(onPhone)
        val barred = limits.read()
        val picked = ArrayList<String>()
        for (g in shelf.genresPlayed()) {
            if (picked.size == GENRE_MIXES) break
            if (!barred.wants(g)) continue
            if (picked.any { GenreNormalizer.isCoveredBy(it, g) || GenreNormalizer.isCoveredBy(g, it) }) continue
            val theirs = shelf.artistsOf(g)
            if (theirs.size >= MIN_GENRE_ARTISTS && theirs.sumOf { shelf.songsBy(it).size } >= MIN_GENRE_SONGS) picked += g
        }
        picked
    }

    /** Puts [mine] and [new] in order, [ownShare] of them the listener's, and what was [heard] lately only if nothing else is left. */
    private fun arrange(
        params: MixParams,
        mine: List<MixCandidate>,
        new: List<MixCandidate>,
        ownShare: Double,
        weights: MixWeights,
        heard: Map<String, Long>,
        barred: Barred,
        ideas: List<MixCandidate> = emptyList(),
    ): BuiltMix {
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
        return BuiltMix(params, chosen, left.sortedByDescending { it.score }.take(SPARE), ideas)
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

        /** Songs shown apart because they can't play here. */
        private const val IDEAS = 10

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

        private const val DISCOVER_ARTISTS = 6

        private const val GENRE_ARTISTS = 8
        private const val GENRE_MIXES = 3
        private const val MIN_GENRE_ARTISTS = 4
        private const val MIN_GENRE_SONGS = 15

        private val MY_TASTE = MixWeights(relation = 0.0, genre = 0.0, listening = 0.40, preference = 0.35, discovery = 0.15, diversity = 0.10)
        private val DISCOVER = MixWeights(relation = 0.25, genre = 0.20, listening = 0.10, preference = 0.15, discovery = 0.25, diversity = 0.05)
        private val GENRE = MixWeights(relation = 0.0, genre = 0.30, listening = 0.20, preference = 0.25, discovery = 0.15, diversity = 0.10)
    }
}
