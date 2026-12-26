package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.library.duplicates.DuplicateRules
import com.stash.core.data.prefs.RadioDepthPreference
import com.stash.core.data.radio.OnPhoneRadio
import com.stash.core.data.radio.RadioEngine
import com.stash.core.data.radio.RadioEngineId
import com.stash.core.data.radio.RadioPreview
import com.stash.core.data.radio.RadioPreviewSong
import com.stash.core.data.radio.RadioPreviewer
import com.stash.core.data.radio.RadioSeed
import com.stash.core.data.radio.RadioStation
import com.stash.core.data.radio.v2.Neighbour
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.radio.v2.SeedNeighbours
import com.stash.core.data.radio.v2.StationArtist
import com.stash.core.data.radio.v2.StationPlan
import com.stash.core.data.recs.ArtistFamilies
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.DailyShuffle
import com.stash.core.data.recs.Freshness
import com.stash.core.data.recs.SongKey
import com.stash.core.model.Track
import com.stash.core.model.YouTubeVideoId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Aincrad's radio: Artist Radio and Track Radio of docs/SMART_MIX.md.
 *
 * - **Who is near** comes from every [CandidateProvider] at once, and from the library itself: artists of the same genres,
 *   and artists the listener keeps in the same playlists. A source that fails or is slow is left out; with none left the
 *   library alone makes the station.
 * - **What plays** is the listener's own songs by those artists, and new ones from YouTube Music, in a share that depends on
 *   "How far from it" ([ownShare]). Each is marked by [SmartMixEngine] and placed by [MixOrder].
 * - **On the phone only** ([PlayableNow], or [startOnPhone]): just the songs that need no connection.
 *
 * What earlier radios learnt stays: the seed's other names and bands are the seed and not a new artist, nothing heard in
 * the last [Freshness.NO_REPEAT_DAYS] days, nothing skipped at once three times, two early skips drop an artist from the
 * station, and the same station opens the same all day and differently tomorrow.
 */
@Singleton
class SmartRadioEngine @Inject constructor(
    private val library: MixLibrary,
    providers: Set<@JvmSuppressWildcards CandidateProvider>,
    private val families: ArtistFamilies,
    private val freshness: Freshness,
    private val limits: MixLimits,
    private val depthPreference: RadioDepthPreference,
    private val playable: PlayableNow,
) : RadioEngine, RadioPreviewer, OnPhoneRadio {

    override val id: RadioEngineId = RadioEngineId.STASH

    /** In one order, whatever order they were bound in: the same station must open the same all day. */
    private val providers = providers.sortedBy { it.source }

    /** Test seams: the clock and the day. */
    internal var now: () -> Long = System::currentTimeMillis
    internal var today: () -> LocalDate = { LocalDate.now() }

    /** A station built for the Start a radio sheet and not started yet. */
    private class Prepared(
        val seed: RadioSeed, val depth: RadioDepth, val onPhone: Boolean, val day: LocalDate, val at: Long,
        val station: Station, val first: List<Track>,
    ) {
        /** Nothing when all it found is what it was started from: that is no station, and another engine may do better. */
        fun songs(): List<Track> = first.takeUnless { station.onlyRepeats(it) }.orEmpty()
    }

    private val preparedLock = Mutex()
    private var prepared: Prepared? = null

    private fun Prepared.serves(seed: RadioSeed, depth: RadioDepth, onPhone: Boolean) = this.seed == seed &&
        this.depth == depth && this.onPhone == onPhone && day == today() && now() - at < PREVIEW_KEPT_MS

    private suspend fun build(seed: RadioSeed, depth: RadioDepth, onPhone: Boolean): Prepared {
        val station = Station(seed, depth, onPhone)
        station.prepare()
        return Prepared(seed, depth, onPhone, today(), now(), station, station.next(BATCH))
    }

    override suspend fun start(seed: RadioSeed): Pair<RadioStation, List<Track>> = start(seed, playable.onPhoneOnly())

    override suspend fun startOnPhone(seed: RadioSeed): Pair<RadioStation, List<Track>> = start(seed, onPhone = true)

    /** The station the sheet showed, when it was this one: what was seen is what plays. It is used once. */
    private suspend fun start(seed: RadioSeed, onPhone: Boolean): Pair<RadioStation, List<Track>> {
        val depth = depthPreference.depth()
        val ready = preparedLock.withLock { prepared.also { prepared = null } }?.takeIf { it.serves(seed, depth, onPhone) }
            ?: build(seed, depth, onPhone)
        return ready.station to ready.songs()
    }

    /** Builds the station and keeps it for [start]. The lock is held while it builds, so a start waits for it. */
    override suspend fun preview(seed: RadioSeed): RadioPreview {
        val depth = depthPreference.depth()
        val onPhone = playable.onPhoneOnly()
        val ready = preparedLock.withLock {
            prepared?.takeIf { it.serves(seed, depth, onPhone) } ?: build(seed, depth, onPhone).also { prepared = it }
        }
        return RadioPreview(
            leans = ready.station.leans(),
            firstUp = ready.songs().mapNotNull { t -> ready.station.nearOf(t)?.let { RadioPreviewSong(t, it) } }.take(PREVIEW_SONGS),
        )
    }

    /**
     * A mix from the same songs a station would play, all at once: [size] of them in order, the best [spare] it left out,
     * and up to [ideas] its sources named that can't play here. [rules] bend the station.
     */
    suspend fun mix(
        seed: RadioSeed, depth: RadioDepth, onPhone: Boolean, size: Int, spare: Int, ideas: Int, rules: StationRules,
    ): StationMix {
        val station = Station(seed, depth, onPhone, rules)
        station.prepare()
        return StationMix(station.choose(size), station.left(spare), station.ideas(ideas))
    }

    class StationMix(val chosen: List<MixCandidate>, val spare: List<MixCandidate>, val suggested: List<MixCandidate>)

    /** How near an artist should be, for how far the listener wants to go: 0..1 of what they said it is. */
    private fun RadioDepth.wants(closeness: Double): Double = when (this) {
        RadioDepth.CLOSE -> closeness
        RadioDepth.MIXED -> 0.5 + closeness / 2
        RadioDepth.FAR -> 1.1 - closeness
    }.coerceIn(0.01, 1.0)

    /** Of the songs that aren't the seed's, how many are the listener's own when there are new ones too. */
    private fun RadioDepth.ownShare(): Double = when (this) {
        RadioDepth.CLOSE -> 0.6
        RadioDepth.MIXED -> 0.4
        RadioDepth.FAR -> 0.2
    }

    private inner class Station(
        seed: RadioSeed,
        private val depth: RadioDepth,
        private val onPhone: Boolean,
        private val rules: StationRules = StationRules(),
    ) : RadioStation {

        private val startedAt = now()

        private val seedSongs: List<SeedSong> = when (seed) {
            is RadioSeed.Song -> listOf(seed)
            is RadioSeed.Artist -> emptyList()
            is RadioSeed.Many -> seed.songs
        }.map { SeedSong(it.title, it.artist, it.ytVideoId) }

        /** The artists it starts from and how much each counts: a song's is 1, one asked for by name 2. */
        private val seedArtists: List<SeedArtist> = run {
            val named = when (seed) {
                is RadioSeed.Artist -> listOf(seed)
                is RadioSeed.Many -> seed.artists
                is RadioSeed.Song -> emptyList()
            }
            (named.map { SeedArtist(it.name, 2.0, it.ytBrowseId) } + seedSongs.map { SeedArtist(it.artist.primaryArtist()) })
                .groupBy { ArtistKey.of(it.name) }.values
                .map { same -> SeedArtist(same.first().name, same.sumOf { it.weight }, same.firstNotNullOfOrNull { it.browseId }) }
                .sortedByDescending { it.weight }
                .take(MAX_SEED_ARTISTS)
        }

        private val daySeed = rules.dice ?: DailyShuffle.seed(
            DailyShuffle.stationKey(seedArtists.map { it.name } + seedSongs.map { "${it.artist}\u0002${it.title}" }), today(),
        )
        private val order = MixOrder(rules.weights)

        private var shelf = LibraryShelf.EMPTY
        private var seedFamilies: List<ArtistFamily> = emptyList()
        private var seedGenres: Map<String, Double> = emptyMap()
        private var ranked: List<StationArtist> = emptyList()
        private val lists = ArrayList<SeedNeighbours>()
        private val pageOf = HashMap<String, String>() // artist key -> its YouTube Music page
        private val idOf = HashMap<String, String>() // artist key -> its MusicBrainz id, when a source said
        private val byGenreOnly = HashSet<String>() // artist keys nobody but the genres put near

        private var heard: Map<String, Long> = emptyMap()
        private var barred = Barred.NOTHING

        private val own = LinkedHashMap<String, MixCandidate>() // the seeds' songs, by song key
        private val pool = LinkedHashMap<String, MixCandidate>() // everyone else's
        private val heardLately = LinkedHashMap<String, MixCandidate>() // what is left out unless nothing else is
        private val unplayable = LinkedHashMap<String, MixCandidate>() // what the sources named and can't play here
        private val seedQueue = ArrayDeque<SeedSong>()
        private val marks = HashMap<Long, LibraryMarks>()
        private val shelved = HashSet<String>() // artist keys whose library songs are in
        private val fetched = HashSet<String>() // artist keys whose new songs were asked for
        private val silent = HashSet<String>() // the ones of them nobody had songs by
        private val explored = HashSet<String>() // artist keys whose own neighbours were asked for
        private var seedSongsFetched = false
        private var unanswered = 0 // rounds of asking for songs, in a row, that brought none
        private val slow: MutableSet<MixSource> = ConcurrentHashMap.newKeySet()

        private val emitted = HashSet<String>() // song keys, and "vid:" ids
        private val nearByTrack = HashMap<Long, List<String>>()
        private val played = HashSet<String>() // the artists near that have played
        private val dropped = HashSet<String>()
        private val skipsSeen = HashMap<String, Int>()
        private var others = 0
        private var othersOwn = 0
        private var position = 0

        /**
         * What [source] answers in time; nothing when it fails. One that was slow is given little time from then on: a
         * station must not wait again and again for a source that is down.
         */
        private suspend fun <T> ask(source: MixSource, atMostMs: Long = WAIT_MS, question: suspend () -> List<T>): List<T> =
            inTime(if (onPhone || source in slow) SHORT_WAIT_MS else atMostMs, question) ?: emptyList<T>().also { slow += source }

        suspend fun prepare() = coroutineScope {
            // MusicBrainz takes one question a second: the station waits a moment for the seeds' families, and a lookup
            // that takes longer still lands for the later batches.
            val familyJobs = seedArtists.map { async { families.within(it.name, if (onPhone) SHORT_WAIT_MS else FAMILY_WAIT_MS) } }
            val shelfJob = async { library.read(onPhone) }
            val heardJob = async { freshness.heard() }
            val barredJob = async { limits.read() }
            val artistJobs = seedArtists.flatMap { s ->
                providers.map { p -> async { s to ask(p.source) { p.relatedArtists(s, depth) } } }
            }
            val songJobs = seedSongs.take(MAX_SEED_SONG_LOOKUPS).flatMap { s ->
                providers.map { p -> async { s to ask(p.source) { p.relatedSongs(s) } } }
            }
            heard = heardJob.await()
            barred = barredJob.await()
            shelf = shelfJob.await()
            seedFamilies = familyJobs.awaitAll()
            seedGenres = genresOfSeeds()

            val named = artistJobs.awaitAll()
            val near = songJobs.awaitAll()
            for ((s, artists) in named) addNeighbours(s.name, s.weight, artists)
            for ((s, songs) in near) addNeighbours(s.artist.primaryArtist(), 1.0, artistsOf(songs))
            if (!onPhone) growFromOwnSongs()
            addFromLibrary()
            rerank()
            for ((s, songs) in near) addFound(s, songs)
            addSeedSongs()
            shelveNeighbours()
            if (!onPhone) {
                if (depth == RadioDepth.FAR) explore()
                fetchMore()
            }
        }

        private fun isSeed(artist: String): Boolean = seedFamilies.any { artist in it }

        /** The genres it started from: the seed songs' own, their artists', and for an artist without any, their songs'. */
        private suspend fun genresOfSeeds(): Map<String, Double> {
            val songs = seedSongs.take(MAX_SEED_SONG_LOOKUPS).mapNotNull { shelf.find(it.artist, it.title) } +
                seedArtists.filter { shelf.genresOf(it.name).isEmpty() }.flatMap { some(shelf.songsBy(it.name), MAX_ARTIST_LIBRARY) }
            mark(songs)
            return (songs.mapNotNull { marks[it.row.id]?.genres } + seedArtists.map { shelf.genresOf(it.name) })
                .flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { (_, w) -> w.max() }
        }

        /** Reads what the phone knows of [songs], once for each. */
        private suspend fun mark(songs: List<LibrarySong>) {
            marks += library.marks(shelf, songs.filter { it.row.id !in marks })
        }

        private fun addNeighbours(seedName: String, weight: Double, artists: List<RelatedArtist>) {
            if (artists.isEmpty()) return
            for (a in artists) {
                a.browseId?.let { pageOf.putIfAbsent(ArtistKey.of(a.name), it) }
                a.mbid?.let { idOf.putIfAbsent(ArtistKey.of(a.name), it) }
            }
            lists += SeedNeighbours(seedName, weight, artists.map { Neighbour(it.name, depth.wants(it.closeness).toFloat()) })
        }

        private fun artistsOf(songs: List<FoundSong>): List<RelatedArtist> =
            songs.map { RelatedArtist(it.artist.primaryArtist(), it.closeness ?: SmartMixEngine.NEUTRAL) }
                .distinctBy { ArtistKey.of(it.name) }

        /**
         * A seed no source places: a small artist, or the name of whoever uploaded the song. What plays next to the
         * listener's own songs of theirs says who is near.
         */
        private suspend fun growFromOwnSongs() = coroutineScope {
            val placed = lists.groupBy { it.seed }.mapValues { (_, l) -> l.sumOf { it.neighbours.size } }
            seedArtists.filter { (placed[it.name] ?: 0) < MIN_NEIGHBOURS }.flatMap { s ->
                shelf.songsBy(s.name).filter { YouTubeVideoId.isValid(it.row.youtubeId) }
                    .sortedByDescending { it.row.playCount }.take(GROW_SONGS)
                    .flatMap { song ->
                        val from = SeedSong(song.row.title, song.row.artist, song.row.youtubeId)
                        providers.map { p -> async { s to ask(p.source) { p.relatedSongs(from) } } }
                    }
            }.awaitAll().forEach { (s, songs) -> addNeighbours(s.name, s.weight, artistsOf(songs)) }
        }

        /** Who the library itself puts near the seeds: the same playlists, the same genres. */
        private suspend fun addFromLibrary() {
            for (s in seedArtists) addNeighbours(s.name, s.weight * PLAYLISTS_SAY, library.artistsTogetherWith(shelf.songsBy(s.name)))
            val said = lists.flatMapTo(HashSet()) { l -> l.neighbours.map { ArtistKey.of(it.name) } }
            for (s in seedArtists) {
                val alike = shelf.artistsLike(shelf.genresOf(s.name).ifEmpty { seedGenres }, MAX_ALIKE)
                addNeighbours(s.name, s.weight * GENRES_SAY, alike)
                alike.mapTo(byGenreOnly) { ArtistKey.of(it.name) }
            }
            byGenreOnly -= said
        }

        private fun rerank() {
            ranked = StationPlan.rank(lists, ::isSeed, depth, daySeed) { key -> if (key in dropped) 0.0 else barred.share(key) }
        }

        /** 1 for the nearest artist of the station, and never less than an unknown one would get. */
        private fun relationOf(artist: StationArtist): Double {
            val best = ranked.firstOrNull()?.score ?: return SmartMixEngine.NEUTRAL
            return SmartMixEngine.NEUTRAL + (1 - SmartMixEngine.NEUTRAL) * (artist.score / best).coerceIn(0.0, 1.0)
        }

        private fun reasonFor(artist: StationArtist, genres: Map<String, Double>): MixReason {
            val shared = if (artist.key in byGenreOnly) GenreLikeness.shared(genres, seedGenres) else null
            return if (shared != null) MixReason.SameGenre(shared) else MixReason.NearArtist(artist.near.toList())
        }

        /** Whether the listener doesn't want it. An artist they don't want recommended still plays when they start from them. */
        private fun isOut(c: MixCandidate): Boolean =
            barred.has(c.songKey, c.song.videoId) || (barred.hasArtist(c.song.artist) && !isSeed(c.song.artist))

        /** Puts a song where it belongs, unless it is banned, blocked or already in. */
        private fun file(c: MixCandidate, into: MutableMap<String, MixCandidate>) {
            if (isOut(c) || c.songKey in emitted) return
            if (c.songKey in own || c.songKey in pool) return
            if (c.songKey in heard) heardLately.putIfAbsent(c.songKey, c) else into[c.songKey] = c
        }

        /** One of the listener's songs, already read by [mark]. */
        private fun fileOwn(
            song: LibrarySong,
            into: MutableMap<String, MixCandidate>,
            relation: Double,
            reason: (genres: Map<String, Double>) -> MixReason,
        ) {
            val m = marks[song.row.id] ?: return
            if (!rules.takes(song, m)) return
            val facts = SongFacts(
                relation = relation,
                genre = GenreLikeness.of(m.genres, seedGenres),
                listening = m.listening,
                preference = shelf.preference(song.row.artist, m.genres, DuplicateRules.isLiked(song.row)),
                discovery = m.discovery,
            )
            val lean = barred.lean(song.row.artist, m.genres)
            file(SmartMixEngine.candidate(song.found(), facts, reason(m.genres), daySeed, rules.weights, lean = lean), into)
        }

        /** Songs from outside: the listener's own copy when there is one, already read by [mark]. */
        private fun fileNew(song: FoundSong, into: MutableMap<String, MixCandidate>, relation: Double, reason: MixReason) {
            shelf.find(song.artist, song.title)?.let { mine -> return fileOwn(mine, into, relation) { reason } }
            val genres = shelf.genresOf(song.artist)
            val facts = SongFacts(
                relation = relation,
                genre = GenreLikeness.of(genres, seedGenres),
                preference = shelf.preference(song.artist, genres, liked = false),
                discovery = 1.0,
            )
            val c = SmartMixEngine.candidate(song, facts, reason, daySeed, rules.weights, lean = barred.lean(song.artist, genres))
            if (!onPhone && song.videoId != null) return file(c, into)
            if (!isOut(c) && c.songKey !in heard) unplayable.putIfAbsent(c.songKey, c)
        }

        /** The songs found next to a seed song. */
        private suspend fun addFound(from: SeedSong, songs: List<FoundSong>) {
            markOwnAmong(songs)
            for (s in songs) {
                if (isSeed(s.artist)) fileNew(s, own, 1.0, MixReason.BySeed(s.artist.primaryArtist()))
                else fileNew(s, pool, depth.wants(s.closeness ?: SmartMixEngine.NEUTRAL), MixReason.NearSong(from.title))
            }
        }

        private suspend fun markOwnAmong(songs: List<FoundSong>) = mark(songs.mapNotNull { shelf.find(it.artist, it.title) })

        /** What it started from: its songs, and the listener's by its artists. */
        private suspend fun addSeedSongs() {
            seedSongs.firstOrNull()?.let { seedQueue += it }
            seedQueue += seedSongs.drop(1).shuffled(Random(daySeed)).filter { rules.replaysSeeds || SongKey.of(it.artist, it.title) !in heard }
            for ((s, family) in seedArtists.zip(seedFamilies)) {
                val all = shelf.songsBy(s.name)
                val theirs = some(all, MAX_SEED_LIBRARY)
                val asOthers = some(shelf.songsBy(family) - all.toSet(), MAX_FAMILY_LIBRARY)
                mark(theirs + asOthers)
                for (song in theirs) fileOwn(song, own, 1.0) { MixReason.BySeed(s.name) }
                for (song in asOthers) fileOwn(song, own, FAMILY_RELATION) { MixReason.BySeed(s.name) }
            }
        }

        /** The songs new to the listener by the artists it started from: asked for once its own run short. */
        private suspend fun fetchSeedSongs() {
            if (onPhone || seedSongsFetched) return
            seedSongsFetched = true
            songsOf(seedArtists.map { RelatedArtist(it.name, 1.0, it.browseId) }).forEach { (a, songs) ->
                markOwnAmong(songs)
                songs.forEach { fileNew(it, own, 1.0, MixReason.BySeed(a.name)) }
            }
        }

        /** The listener's songs by the artists near: the most played and liked, and as many of the rest by today's dice. */
        private suspend fun shelveNeighbours() {
            val theirs = ranked.filter { shelved.add(it.key) }
                .map { a -> a to some(shelf.songsBy(a.name).filterNot { isSeed(it.row.artist) }, MAX_ARTIST_LIBRARY) }
            mark(theirs.flatMap { it.second })
            for ((a, songs) in theirs) for (s in songs) fileOwn(s, pool, relationOf(a)) { reasonFor(a, it) }
        }

        private fun some(songs: List<LibrarySong>, most: Int): List<LibrarySong> {
            if (songs.size <= most) return songs
            val known = songs.sortedWith(
                compareByDescending<LibrarySong> { DuplicateRules.isLiked(it.row) }
                    .thenByDescending { it.row.playCount }.thenBy { it.row.id },
            )
            return known.take(most / 2) + known.drop(most / 2).shuffled(Random(daySeed)).take(most - most / 2)
        }

        private suspend fun songsOf(artists: List<RelatedArtist>): List<Pair<RelatedArtist, List<FoundSong>>> = coroutineScope {
            artists.map { a -> async { a to providers.map { p -> async { ask(p.source) { p.songsBy(a) } } }.awaitAll().flatten() } }.awaitAll()
        }

        /** New songs by the next artists near. False when there is no one left to ask about, or no one answers. */
        private suspend fun fetchMore(): Boolean {
            if (unanswered >= MAX_UNANSWERED) return false
            val next = ranked.filter { it.key !in fetched && it.key !in dropped }.take(FETCH_ARTISTS)
            if (next.isEmpty()) return explore()
            fetched += next.map { it.key }
            val byKey = next.associateBy { it.key }
            val found = songsOf(next.map { RelatedArtist(it.name, 1.0, pageOf[it.key]) })
            unanswered = if (found.all { it.second.isEmpty() }) unanswered + 1 else 0
            for ((a, songs) in found) {
                if (songs.isEmpty()) silent += ArtistKey.of(a.name)
                markOwnAmong(songs)
                val artist = byKey.getValue(ArtistKey.of(a.name))
                for (s in songs) if (!isSeed(s.artist)) fileNew(s, pool, relationOf(artist), reasonFor(artist, shelf.genresOf(s.artist)))
            }
            return true
        }

        /** One step further: who is near the artists that are near. False when it can't go on. */
        private suspend fun explore(): Boolean {
            val from = ranked.filter { it.key !in explored && it.key !in dropped }.take(EXPLORE_ARTISTS)
            if (from.isEmpty() || explored.size >= MAX_EXPLORED) return false
            explored += from.map { it.key }
            val found = coroutineScope {
                from.flatMap { a ->
                    providers.map { p -> async { a to ask(p.source, EXPLORE_WAIT_MS) { p.relatedArtists(SeedArtist(a.name, browseId = pageOf[a.key]), depth) } } }
                }.awaitAll()
            }
            // Near a seed's neighbour is near that seed, only less.
            for ((a, artists) in found) addNeighbours(a.near.first(), FURTHER_SAYS, artists)
            val before = ranked.size
            rerank()
            shelveNeighbours()
            return ranked.size > before
        }

        /** Early skips since it started: one passes the artist over for a while, two take it out. */
        private suspend fun learnFromSkips() {
            for ((key, times) in freshness.earlySkippedArtists(startedAt)) {
                if (times <= (skipsSeen[key] ?: 0)) continue
                skipsSeen[key] = times
                if (times < Freshness.DROP_AFTER_SKIPS) { order.passOver(key); continue }
                dropped += key
                pool.values.removeAll { it.artistKey == key }
                heardLately.values.removeAll { it.artistKey == key && !isSeed(it.song.artist) }
                rerank()
            }
        }

        /** What the listener said no to, or asked for less of, since the last batch. */
        private suspend fun learnFromTastes() {
            val latest = limits.read()
            if (latest == barred) return
            (latest.lessArtists - barred.lessArtists).forEach(order::passOver)
            barred = latest
            for (songs in listOf(own, pool, heardLately)) songs.values.removeAll { isOut(it) }
            rerank()
        }

        suspend fun next(size: Int): List<Track> = choose(size).map { c ->
            c.song.asTrack().also { if (c.reason !is MixReason.BySeed) nearByTrack[it.id] = nearOf(c) }
        }

        /** The next [size] songs, or fewer when it runs out. */
        suspend fun choose(size: Int): List<MixCandidate> {
            if (position > 0) {
                learnFromSkips()
                learnFromTastes()
                // A family lookup that outlasted the start has landed by now.
                val latest = seedArtists.map { families.known(it.name) }
                if (latest != seedFamilies) {
                    seedFamilies = latest
                    pool.values.removeAll { isSeed(it.song.artist) }
                    rerank()
                }
            }
            if (position > 0) unanswered = 0
            // The connection can go while a station plays: what is on the phone goes on.
            val phone = onPhone || playable.onPhoneOnly()
            val out = ArrayList<MixCandidate>(size)
            while (out.size < size) {
                val c = pick(phone) ?: break
                if (c.song.videoId?.let { !emitted.add("vid:$it") } == true) continue // two titles, one video
                out += c
                position++
            }
            return out
        }

        /** The best [count] of the songs it hasn't played. */
        fun left(count: Int): List<MixCandidate> =
            (own.values + pool.values).filter { it.playsNow(onPhone) }.sortedByDescending { it.score }.take(count)

        /**
         * Up to [count] songs the sources named that can't play here, one for each artist. With the phone's songs alone that
         * is all that isn't on it; else, songs by artists near that YouTube Music doesn't have.
         */
        suspend fun ideas(count: Int): List<MixCandidate> {
            fun found() = unplayable.values.filter { it.songKey !in emitted }.sortedByDescending { it.score }.distinctBy { it.artistKey }
            if (found().size < count) {
                val new = ranked.filter { shelf.songsBy(it.name).isEmpty() && (if (onPhone) it.key !in fetched else it.key in silent) }.take(count)
                val byKey = new.associateBy { it.key }
                val songs = coroutineScope {
                    new.flatMap { a ->
                        val artist = RelatedArtist(a.name, 1.0, pageOf[a.key], idOf[a.key])
                        providers.map { p ->
                            async { a.key to inTime(IDEAS_WAIT_MS) { (if (onPhone) p.songsBy(artist) else emptyList()).ifEmpty { p.namedSongsBy(artist) } }.orEmpty() }
                        }
                    }.awaitAll()
                }
                for ((key, theirs) in songs) {
                    val artist = byKey.getValue(key)
                    for (s in theirs.take(IDEAS_EACH)) if (!isSeed(s.artist)) fileNew(s, pool, relationOf(artist), reasonFor(artist, shelf.genresOf(s.artist)))
                }
            }
            return found().take(count)
        }

        override suspend fun nextBatch(): List<Track> = next(BATCH)

        /** Whether [songs] are only the songs it started from. */
        fun onlyRepeats(songs: List<Track>): Boolean {
            val given = seedSongs.mapTo(HashSet()) { SongKey.of(it.artist, it.title) }
            return songs.all { SongKey.of(it.artist, it.title) in given }
        }

        private fun MixCandidate.playsNow(phone: Boolean) =
            songKey !in emitted && if (phone) song.track?.isDownloaded == true else song.track != null || song.videoId != null

        /** The song for the next place, already placed; null when the station is over. */
        private suspend fun pick(phone: Boolean): MixCandidate? {
            val seedTurn = rules.seedEvery?.let { position % it == 0 } ?: StationPlan.isSeedSlot(position)
            val c = (if (seedTurn) seedPick(phone) ?: otherPick(phone) else otherPick(phone) ?: seedPick(phone))
                ?: heardPick(phone) ?: return null
            emitted += c.songKey
            own -= c.songKey
            pool -= c.songKey
            heardLately -= c.songKey
            order.place(c, families.known(c.song.artist))
            if (c.reason !is MixReason.BySeed) {
                others++
                if (c.inLibrary) othersOwn++
                played += c.artistKey
            }
            return c
        }

        private suspend fun seedPick(phone: Boolean): MixCandidate? {
            while (seedQueue.isNotEmpty()) seedSong(seedQueue.removeFirst(), phone)?.let { return it }
            order.best(own.values.filter { it.playsNow(phone) })?.let { return it }
            if (phone || seedSongsFetched) return null
            fetchSeedSongs()
            return order.best(own.values.filter { it.playsNow(phone) })
        }

        /** A song it started from: it plays whenever it can, heard lately or not. */
        private suspend fun seedSong(song: SeedSong, phone: Boolean): MixCandidate? {
            if (SongKey.of(song.artist, song.title) in emitted) return null
            val found = shelf.find(song.artist, song.title)?.found()
                ?: if (phone) return null else song.videoId?.takeIf(YouTubeVideoId::isValid)?.let { FoundSong(song.artist, song.title, videoId = it) }
                    ?: providers.firstNotNullOfOrNull { p -> ask(p.source) { listOfNotNull(p.find(song)) }.firstOrNull() }
                    ?: return null
            return SmartMixEngine.candidate(found, SongFacts(relation = 1.0), MixReason.BySeed(song.artist.primaryArtist()), daySeed)
                .takeIf { it.playsNow(phone) }
        }

        /** A song by someone near: the listener's own and new ones in turn, by the station's share of each. */
        private suspend fun otherPick(phone: Boolean): MixCandidate? {
            while (true) {
                val (mine, new) = pool.values.filter { it.playsNow(phone) }.partition { it.inLibrary }
                val ownTurn = phone || othersOwn < (rules.ownShare ?: depth.ownShare()) * (others + 1)
                kept(if (ownTurn) mine else new)?.let { return it }
                // New songs' turn and none fits: more artists before the listener's own take the place.
                if (!ownTurn && fetchMore()) continue
                kept(if (ownTurn) new else mine)?.let { return it }
                if (!phone && fetchMore()) continue
                return order.best(mine + new)
            }
        }

        /** The best of [from] that keeps the rules worth keeping while there is anyone else to play. */
        private fun kept(from: List<MixCandidate>): MixCandidate? = order.best(from, 0) ?: order.best(from, 1)

        /** Nothing else is left: what was heard longest ago. */
        private fun heardPick(phone: Boolean): MixCandidate? = order.best(
            heardLately.values.filter { it.playsNow(phone) }.sortedBy { heard[it.songKey] ?: 0L }.take(BATCH),
        )

        private fun nearOf(c: MixCandidate): List<String> =
            (c.reason as? MixReason.NearArtist)?.seeds ?: ranked.firstOrNull { it.key == c.artistKey }?.near?.toList().orEmpty()

        /** The seeds [track] sits near; null for one of the seeds' own songs. */
        fun nearOf(track: Track): List<String>? = nearByTrack[track.id]

        /** The artists it draws on most, for "Leans on …": only those it has songs by. */
        fun leans(): List<String> {
            val has = pool.values.mapTo(HashSet(played)) { it.artistKey }
            return ranked.filter { it.key in has }.take(LEANS).map { it.name }
        }
    }

    private companion object {
        const val BATCH = 12
        const val MAX_SEED_ARTISTS = 8
        const val MAX_SEED_SONG_LOOKUPS = 5

        /** Fewer artists near a seed than this, and its own songs are asked about too. */
        const val MIN_NEIGHBOURS = 5
        const val GROW_SONGS = 2
        const val MAX_ALIKE = 30

        /** Artists whose new songs are asked for at a time, and whose neighbours are. */
        const val FETCH_ARTISTS = 8
        const val EXPLORE_ARTISTS = 4
        const val MAX_EXPLORED = 24

        /** How much each way of being near says, next to a source that names the artist as near. */
        const val PLAYLISTS_SAY = 0.6
        const val GENRES_SAY = 0.4
        const val FURTHER_SAYS = 0.4

        /** The listener's songs by one artist that enter at a time: the station chooses among them. */
        const val MAX_ARTIST_LIBRARY = 20
        const val MAX_SEED_LIBRARY = 60
        const val MAX_FAMILY_LIBRARY = 20
        const val FAMILY_RELATION = 0.7

        /** How long an answer is waited for. */
        const val WAIT_MS = 6_000L
        const val EXPLORE_WAIT_MS = 2_500L

        /** Only a mix asks for ideas, in the background: a source that takes one question a second gets to answer them. */
        const val IDEAS_WAIT_MS = 12_000L
        const val IDEAS_EACH = 3

        /**
         * The same for a source that was slow before, and with the phone's songs alone: there the sources only help to
         * choose.
         */
        const val SHORT_WAIT_MS = 1_500L
        const val FAMILY_WAIT_MS = 3_000L
        const val MAX_UNANSWERED = 2

        const val PREVIEW_SONGS = 3
        const val LEANS = 4
        const val PREVIEW_KEPT_MS = 10L * 60 * 1000
    }
}
