package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.db.chunkedForBind
import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.RecsHistoryDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.db.dao.TrackTagDao
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.genre.ArtistGenreRepository
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.genre.WeightedGenre
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.library.duplicates.DuplicateRules
import com.stash.core.data.mapper.toDomain
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.SongKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ln1p
import kotlin.math.pow
import kotlin.math.sqrt

/** One of the listener's songs, as a mix sees it. */
class LibrarySong(val row: TrackEntity) {
    /** [SongKey] of the song: the library already holds its words. */
    val songKey: String =
        if (row.canonicalTitle.isBlank()) SongKey.of(row.artist, row.title) else row.canonicalArtist + "|" + row.canonicalTitle

    fun found(): FoundSong = FoundSong(
        artist = row.artist,
        title = row.title,
        track = row.toDomain(),
        videoId = row.youtubeId?.takeIf { it.isNotBlank() },
        album = row.album,
        durationMs = row.durationMs,
    )
}

/** Genres as weights, for telling how alike two artists or songs are. */
object GenreLikeness {
    /** How much of a genre its broader ones carry: "indie rock" is rock too, but not every rock song is near it. */
    private const val BROADER = 0.5

    /** [genres] with the ones [broader] than each added at a part of its weight. */
    fun spread(genres: List<WeightedGenre>, broader: (String) -> List<String>): Map<String, Double> {
        val out = HashMap<String, Double>()
        for (g in genres) {
            out.merge(g.genre, g.weight.toDouble(), ::maxOf)
            for (broad in broader(g.genre)) out.merge(broad, g.weight * BROADER, ::maxOf)
        }
        return out
    }

    /** 0 when they share nothing, 1 when they are the same; null when one of them has no genre, which says nothing. */
    fun of(a: Map<String, Double>, b: Map<String, Double>): Double? {
        if (a.isEmpty() || b.isEmpty()) return null
        val shared = a.entries.sumOf { (genre, w) -> w * (b[genre] ?: 0.0) }
        return (shared / (length(a) * length(b))).coerceIn(0.0, 1.0)
    }

    /** The genre two artists share the most of. */
    fun shared(a: Map<String, Double>, b: Map<String, Double>): String? =
        a.keys.filter { it in b }.maxWithOrNull(compareBy<String> { a.getValue(it) * b.getValue(it) }.thenBy { it })

    private fun length(m: Map<String, Double>): Double = sqrt(m.values.sumOf { it * it })
}

/**
 * The listener's songs when a mix is built, with what they say about the listener: how often each artist is played, which
 * songs are liked, which genres come back. Everything is on the phone; nothing here asks anyone.
 */
class LibraryShelf(
    val songs: List<LibrarySong>,
    private val genres: ArtistGenreIndex,
    /** Plays of each song lately, a play counting for less the older it is. */
    private val plays: Map<Long, Double>,
) {
    private val byKey: Map<String, LibrarySong> =
        songs.groupingBy { it.songKey }.reduce { _, a, b -> if (DuplicateRules.keeperOrder.compare(a.row, b.row) <= 0) a else b }

    /** By each name in a song's credit. */
    private val byArtist: Map<String, List<LibrarySong>>

    /** One spelling for each artist that leads a song here, under its key. */
    private val artists: Map<String, String>

    init {
        val index = HashMap<String, MutableList<LibrarySong>>()
        val names = HashMap<String, String>()
        for ((credit, theirs) in byKey.values.groupBy { it.row.artist }) {
            for (key in ArtistKey.creditKeys(credit)) index.getOrPut(key) { mutableListOf() } += theirs
            credit.primaryArtist().takeIf { it.isNotBlank() }?.let { names.putIfAbsent(ArtistKey.of(it), it) }
        }
        byArtist = index
        artists = names
    }

    private val genreNames: Set<String> by lazy {
        artists.values.flatMapTo(HashSet()) { name -> genres.genresFor(name).orEmpty().map { it.genre } }
    }

    /** The genres here broader than each: worked out once, as every artist and song is read by it. */
    private val broader = ConcurrentHashMap<String, List<String>>()

    private fun spread(list: List<WeightedGenre>): Map<String, Double> = GenreLikeness.spread(list) { genre ->
        broader.getOrPut(genre) { genreNames.filter { GenreNormalizer.isCoveredBy(it, genre) } }
    }

    /** Every song once: the copies of one count as the best of them. */
    val all: Collection<LibrarySong> get() = byKey.values

    /** The listener's own copy of a song, whatever it was found by. */
    fun find(artist: String, title: String): LibrarySong? = byKey[SongKey.of(artist, title)]

    /** The songs that name [artist] in their credit. */
    fun songsBy(artist: String): List<LibrarySong> = byArtist[ArtistKey.of(artist)].orEmpty()

    /** The songs by [family]: the artist and its other names and bands. */
    fun songsBy(family: ArtistFamily): List<LibrarySong> =
        byKey.values.groupBy { it.row.artist }.filterKeys { it in family }.values.flatten()

    /** [artist]'s genres; empty when none are known. */
    fun genresOf(artist: String): Map<String, Double> = spread(genres.genresFor(artist).orEmpty())

    /** A song's genres from its own [tags], or its artist's when it has none. */
    internal fun genresOf(song: LibrarySong, tags: List<LastFmTag>): Map<String, Double> =
        GenreNormalizer.topGenres(tags).takeIf { it.isNotEmpty() }?.let(::spread) ?: genresOf(song.row.artist)

    /** The artists here whose genres are most like [wanted], the nearest first, with how near. */
    fun artistsLike(wanted: Map<String, Double>, limit: Int): List<RelatedArtist> {
        if (wanted.isEmpty()) return emptyList()
        return artists.values
            .mapNotNull { name -> GenreLikeness.of(genresOf(name), wanted)?.takeIf { it >= MIN_LIKENESS }?.let { name to it } }
            .sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
            .take(limit)
            .map { (name, near) -> RelatedArtist(name, near) }
    }

    /** How much each artist is played, 0..1 next to the most played one. By [ArtistKey]. */
    private val artistTaste: Map<String, Double> by lazy {
        val sums = HashMap<String, Double>()
        for (s in byKey.values) {
            val played = (plays[s.row.id] ?: 0.0) + if (DuplicateRules.isLiked(s.row)) LIKE_AS_PLAYS else 0.0
            if (played > 0.0) sums.merge(ArtistKey.of(s.row.artist.primaryArtist()), played, Double::plus)
        }
        relative(sums)
    }

    /** How much each genre is played, 0..1 next to the most played one. */
    private val genreTaste: Map<String, Double> by lazy {
        val sums = HashMap<String, Double>()
        for ((key, taste) in artistTaste) {
            val name = artists[key] ?: continue
            for (g in genres.genresFor(name).orEmpty()) sums.merge(g.genre, taste * g.weight, Double::plus)
        }
        relative(sums)
    }

    /** The artists played and liked most, with how much next to the first, 0..1. */
    fun favourites(limit: Int): List<Pair<String, Double>> = artistTaste.entries
        .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        .mapNotNull { (key, taste) -> artists[key]?.let { it to taste } }
        .take(limit)

    /** The genres played, the most played first. */
    fun genresPlayed(): List<String> =
        genreTaste.entries.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key }).map { it.key }

    /** The artists here known to be of [genre] ([GENRE_FITS]). */
    fun artistsOf(genre: String): List<String> = artists.values.filter { (genresOf(it)[genre] ?: 0.0) >= GENRE_FITS }

    private val mostPlayed: Double by lazy { plays.values.maxOrNull() ?: 0.0 }

    private fun relative(sums: Map<String, Double>): Map<String, Double> {
        val most = sums.values.maxOrNull() ?: return emptyMap()
        return sums.mapValues { ln1p(it.value) / ln1p(most) }
    }

    /**
     * How much the listener leans to a song: 1 for a liked one, less by how much its artist or its genres are played.
     * Null when nothing here says: that is not a no.
     */
    fun preference(artist: String, genres: Map<String, Double>, liked: Boolean): Double? {
        if (liked) return 1.0
        val byArtist = artistTaste[ArtistKey.of(artist.primaryArtist())]?.let { 0.5 + 0.4 * it }
        val byGenre = genres.entries.mapNotNull { (g, w) -> genreTaste[g]?.let { it * w } }.maxOrNull()?.let { 0.5 + 0.25 * it }
        return listOfNotNull(byArtist, byGenre).maxOrNull()
    }

    /** How much a song is played, 0..1 next to the most played one. */
    internal fun played(id: Long): Double = if (mostPlayed <= 0.0) 0.0 else ln1p(plays[id] ?: 0.0) / ln1p(mostPlayed)

    companion object {
        /** Two artists less alike than this aren't near: they share a stray tag. */
        const val MIN_LIKENESS = 0.5

        /** A song or an artist carries a genre from this weight on: it is one of its main ones, or broader than its main one. */
        const val GENRE_FITS = 0.45

        /** A liked song counts for its artist as this many plays of today. */
        private const val LIKE_AS_PLAYS = 1.0

        val EMPTY = LibraryShelf(emptyList(), ArtistGenreIndex.EMPTY, emptyMap())
    }
}

/** A library song's marks that don't depend on the mix: [SongFacts.listening], [SongFacts.discovery], and its genres. */
data class LibraryMarks(val listening: Double?, val discovery: Double, val genres: Map<String, Double>)

/** Reads the library for mixes. */
@Singleton
class MixLibrary @Inject constructor(
    private val tracks: TrackDao,
    private val tags: TrackTagDao,
    private val artistGenres: ArtistGenreDao,
    private val events: ListeningEventDao,
    private val skips: TrackSkipEventDao,
    private val history: RecsHistoryDao,
) {
    /** Test seam: the clock. */
    internal var now: () -> Long = System::currentTimeMillis

    /** The songs a mix may play: all that can, or with [onPhoneOnly] the ones that need no connection. */
    suspend fun read(onPhoneOnly: Boolean): LibraryShelf = withContext(Dispatchers.Default) {
        val rows = if (onPhoneOnly) tracks.getAllDownloaded() else tracks.getStreamLibrary()
        val at = now()
        val plays = events.getPlayCountsSinceWithLatest(at - TASTE_WINDOW_MS).associate {
            it.trackId to it.plays * 0.5.pow((at - it.latestPlayedAt).coerceAtLeast(0L).toDouble() / TASTE_HALF_LIFE_MS)
        }
        LibraryShelf(
            rows.filter { it.title.isNotBlank() && it.artist.isNotBlank() }.map(::LibrarySong),
            ArtistGenreRepository.toIndex(artistGenres.observeAll().first()),
            plays,
        )
    }

    /** What the phone knows about each of [songs]. By track id. */
    suspend fun marks(shelf: LibraryShelf, songs: List<LibrarySong>): Map<Long, LibraryMarks> = withContext(Dispatchers.Default) {
        if (songs.isEmpty()) return@withContext emptyMap()
        val ids = songs.map { it.row.id }.distinct()
        val since = now() - HABIT_WINDOW_MS
        val finished = ids.chunkedForBind { events.getCompletionStatsSince(it, since) }.associateBy { it.trackId }
        val skipped = ids.chunkedForBind { skips.getSkipStatsSince(it, since) }.associateBy { it.trackId }
        val tagged = ids.chunkedForBind { tags.getByTracks(it) }.groupBy { it.trackId }
        songs.associate { song ->
            val id = song.row.id
            val done = finished[id]?.takeIf { it.total > 0 }?.let { it.completed.toDouble() / it.total }
            id to LibraryMarks(
                listening = listening(shelf.played(id), done, skipped[id]?.skips ?: 0, skipped[id]?.plays ?: 0),
                discovery = discovery(song.row.lastPlayed?.toEpochMilli()),
                genres = shelf.genresOf(song, tagged[id].orEmpty().map { LastFmTag(it.tag, it.weight) }),
            )
        }
    }

    /** The artists the listener keeps in the same playlists as [songs], the closest first. */
    suspend fun artistsTogetherWith(songs: List<LibrarySong>): List<RelatedArtist> {
        val ids = songs.map { it.row.id }.distinct().take(MAX_TOGETHER_SONGS)
        if (ids.isEmpty()) return emptyList()
        val together = history.artistsTogether(ids, MAX_PLAYLIST_SONGS, MAX_TOGETHER)
        val most = together.maxOfOrNull { it.playlists } ?: return emptyList()
        return together.map { RelatedArtist(it.artist.primaryArtist(), 0.3 + 0.4 * it.playlists / most) }
            .distinctBy { ArtistKey.of(it.name) }
    }

    /** Null when the song has no plays and no skips: it says nothing yet. */
    private fun listening(played: Double, finished: Double?, skips: Int, plays: Int): Double? {
        if (played == 0.0 && plays == 0 && skips == 0) return null
        val skipRate = if (plays + skips == 0) 0.0 else skips.toDouble() / (plays + skips)
        return (0.5 + 0.3 * played + 0.4 * ((finished ?: 0.5) - 0.5) - 0.5 * skipRate).coerceIn(0.0, 1.0)
    }

    private fun discovery(lastPlayedAt: Long?): Double =
        if (lastPlayedAt == null) 1.0 else ((now() - lastPlayedAt).toDouble() / FORGOTTEN_MS).coerceIn(0.0, 1.0)

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000

        /** How far back the listener's taste is read, and how fast a play stops counting. */
        const val TASTE_WINDOW_MS = 180 * DAY_MS
        const val TASTE_HALF_LIFE_MS = 30 * DAY_MS

        /** How far back it is read whether a song is finished or skipped. */
        const val HABIT_WINDOW_MS = 60 * DAY_MS

        /** Not heard for this long is as good as new. */
        const val FORGOTTEN_MS = 120 * DAY_MS

        const val MAX_TOGETHER_SONGS = 300
        const val MAX_PLAYLIST_SONGS = 200
        const val MAX_TOGETHER = 30
    }
}
