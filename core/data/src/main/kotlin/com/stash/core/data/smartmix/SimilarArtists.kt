package com.stash.core.data.smartmix

import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistFamilies
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.ArtistSummary
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/** An artist near another one. [browseId]: its page on YouTube Music, when a source gave it. */
data class SimilarArtist(val name: String, val browseId: String?, val avatarUrl: String?, val inLibrary: Boolean = false) {
    val key: String get() = ArtistKey.of(name)
}

/**
 * The artists near one, for its page: the ones YouTube Music's page already names, ListenBrainz's similar artists and what
 * the listener's own playlists and genres put together. The more of them name an artist, the sooner it comes.
 */
@Singleton
class SimilarArtists @Inject constructor(
    providers: Set<@JvmSuppressWildcards CandidateProvider>,
    private val library: MixLibrary,
    private val families: ArtistFamilies,
    private val limits: MixLimits,
    private val yt: YTMusicApiClient,
) {
    /** YouTube Music's own list comes with the artist's page: it isn't asked again. */
    private val providers = providers.filter { it.source != MixSource.YOUTUBE_MUSIC }.sortedBy { it.source }

    /**
     * What the page and the phone say, at once, and then with what the other sources add. [theirs]: the artists on
     * [artist]'s page.
     */
    fun of(artist: String, browseId: String?, theirs: List<ArtistSummary>): Flow<List<SimilarArtist>> = flow {
        val barred = limits.read()
        val shelf = library.read(onPhoneOnly = false)
        val votes = Votes()
        votes.add(theirs.mapIndexed { i, a -> RelatedArtist(a.name, 1.0 - LAST_OF_PAGE * i / theirs.size, a.id) }, 1.0)
        votes.add(library.artistsTogetherWith(shelf.songsBy(artist)), PLAYLISTS_SAY)
        val alike = shelf.artistsLike(shelf.genresOf(artist), MAX_ALIKE)
        val photos = theirs.associate { ArtistKey.of(it.name) to it.avatarUrl }

        fun list(family: ArtistFamily): List<SimilarArtist> = votes.ranked(alike)
            .filterNot { ArtistKey.of(it.name) == ArtistKey.of(artist) || it.name in family || barred.hasArtist(it.name) }
            .take(MAX)
            .map { SimilarArtist(it.name, it.browseId, photos[ArtistKey.of(it.name)], inLibrary = shelf.songsBy(it.name).isNotEmpty()) }

        emit(list(families.known(artist)))
        val family = coroutineScope {
            val asked = async { families.within(artist, FAMILY_WAIT_MS) }
            val seed = SeedArtist(artist, browseId = browseId)
            providers.map { p -> async { inTime(WAIT_MS) { p.relatedArtists(seed, RadioDepth.MIXED) }.orEmpty() } }
                .awaitAll().forEach { votes.add(it, 1.0) }
            asked.await()
        }
        emit(list(family))
    }.distinctUntilChanged()

    /** [artist]'s page on YouTube Music, looked up by name when no source gave it; null when there is none. */
    suspend fun page(artist: SimilarArtist): ArtistSummary? {
        artist.browseId?.let { return ArtistSummary(it, artist.name, artist.avatarUrl) }
        return inTime(WAIT_MS) { listOfNotNull(yt.resolveArtist(artist.name)) }?.firstOrNull()
            ?.takeIf { ArtistKey.of(it.name) == artist.key }
    }

    /** How near each artist is, by everyone who named it. */
    private class Votes {
        private val scores = LinkedHashMap<String, Double>()
        private val names = HashMap<String, RelatedArtist>()

        fun add(list: List<RelatedArtist>, says: Double) = list.forEach { a ->
            val key = ArtistKey.of(a.name)
            if (key.isBlank()) return@forEach
            scores.merge(key, a.closeness * says, Double::plus)
            // The spelling that came first, with the page of whoever knows it.
            names.merge(key, a) { old, new -> if (old.browseId == null) old.copy(browseId = new.browseId) else old }
        }

        /** The nearest first. [alike] shares the artist's genres: that alone says little, so it only moves up one already named. */
        fun ranked(alike: List<RelatedArtist>): List<RelatedArtist> {
            val byGenre = alike.associate { ArtistKey.of(it.name) to it.closeness * GENRES_SAY }
            return scores.entries.sortedByDescending { (key, score) -> score + (byGenre[key] ?: 0.0) }.map { names.getValue(it.key) }
        }
    }

    private companion object {
        const val WAIT_MS = 6_000L
        const val FAMILY_WAIT_MS = 1_500L
        const val MAX_ALIKE = 30
        const val MAX = 20

        /** How much less the last artist of YouTube Music's list is near than its first. */
        const val LAST_OF_PAGE = 0.5
        const val PLAYLISTS_SAY = 0.6
        const val GENRES_SAY = 0.4
    }
}
