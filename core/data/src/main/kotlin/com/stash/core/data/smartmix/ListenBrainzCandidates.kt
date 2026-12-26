package com.stash.core.data.smartmix

import com.stash.core.common.AppVersionProvider
import com.stash.core.common.catalogueUserAgent
import com.stash.core.common.source.SourceGate
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.identity.identityKey
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.source.SourceCache
import com.stash.core.data.source.SourceFreshness
import com.stash.core.data.source.SourceHttp
import com.stash.core.data.source.SourceReply
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ListenBrainz as a mix's source: the artists its listeners play next to one, from its public artist radio.
 *
 * Their rules (read 2026-12-25): no account needed, never more than one request a second from an app, and an app that
 * says who it is. An artist is asked for by the MusicBrainz id the library's songs were placed with; without one, or with
 * two artists of one name, it isn't asked: a name alone could be anyone's. Nothing else is sent.
 *
 * It can't play anything: the songs of its artists come from the library and YouTube Music. For an artist neither has, the
 * songs its listeners play most are ideas to show ([namedSongsBy]).
 */
@Singleton
class ListenBrainzCandidates @Inject constructor(
    okHttpClient: OkHttpClient,
    appVersion: AppVersionProvider,
    cache: SourceCache,
    private val identities: SongIdentityDao,
) : CandidateProvider {

    /** Test seams: the address and the pace. */
    internal var root: HttpUrl = ROOT.toHttpUrl()
    internal var gate = SourceGate("ListenBrainz", MIN_INTERVAL_MS)

    private val http by lazy { SourceHttp(okHttpClient, appVersion.catalogueUserAgent(), gate, cache.cache, KEPT) }

    override val source = MixSource.LISTENBRAINZ

    override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> {
        val mbid = identities.placedSongs(identityKey(seed.name)).map { it.artistId }.distinct().singleOrNull() ?: return emptyList()
        val url = root.newBuilder().addPathSegments("1/lb-radio/artist").addPathSegment(mbid)
            .addQueryParameter("mode", depth.mode())
            .addQueryParameter("max_similar_artists", MAX_ARTISTS.toString())
            .addQueryParameter("max_recordings_per_artist", "1")
            .addQueryParameter("pop_begin", "0")
            .addQueryParameter("pop_end", "100")
            .build()
        val answer = http.get(url.toString(), TIMEOUT_MS) as? SourceReply.Answer ?: return emptyList()
        return if (answer.ok) read(answer.body, mbid) else emptyList()
    }

    /** `{ artist id: [ { similar_artist_mbid, similar_artist_name, … } ] }`. It says who is near, not how near. */
    private fun read(body: String, seedId: String): List<RelatedArtist> {
        val byArtist = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
        return byArtist.entries.mapNotNull { (id, recordings) ->
            val first = (recordings as? JsonArray)?.firstOrNull() as? JsonObject ?: return@mapNotNull null
            if (id == seedId || first.text("similar_artist_mbid") == seedId) return@mapNotNull null
            first.text("similar_artist_name")?.takeIf { it.isNotBlank() }?.let { RelatedArtist(it, CLOSENESS, mbid = id) }
        }
    }

    override suspend fun namedSongsBy(artist: RelatedArtist): List<FoundSong> {
        val mbid = artist.mbid ?: return emptyList()
        val url = root.newBuilder().addPathSegments("1/popularity/top-recordings-for-artist").addPathSegment(mbid).build()
        val answer = http.get(url.toString(), TIMEOUT_MS) as? SourceReply.Answer ?: return emptyList()
        val list = if (answer.ok) runCatching { Json.parseToJsonElement(answer.body) }.getOrNull() as? JsonArray else null
        return list.orEmpty().take(MAX_SONGS).mapNotNull { it as? JsonObject }.mapNotNull { song ->
            val title = song.text("recording_name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            FoundSong(
                artist = song.text("artist_name")?.takeIf { it.isNotBlank() } ?: artist.name,
                title = title,
                album = song.text("release_name").orEmpty(),
                durationMs = song.text("length")?.toLongOrNull() ?: 0L,
            )
        }
    }

    private fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull

    /** How far from the artist their radio is asked to go. */
    private fun RadioDepth.mode(): String = when (this) {
        RadioDepth.CLOSE -> "easy"
        RadioDepth.MIXED -> "medium"
        RadioDepth.FAR -> "hard"
    }

    private companion object {
        const val ROOT = "https://api.listenbrainz.org/"
        const val MIN_INTERVAL_MS = 1_100L
        const val TIMEOUT_MS = 5_000L
        const val MAX_ARTISTS = 30
        const val MAX_SONGS = 5
        const val CLOSENESS = 0.6
        const val DAY_S = 24L * 60 * 60
        val KEPT = SourceFreshness(foundS = 7 * DAY_S, missingS = DAY_S)
    }
}
