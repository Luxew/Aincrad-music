package com.stash.core.data.smartmix

import com.stash.core.common.AppVersionProvider
import com.stash.core.common.catalogueUserAgent
import com.stash.core.common.source.SourceGate
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.identity.identityKey
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceCache
import com.stash.core.data.source.SourceFreshness
import com.stash.core.data.source.SourceHttp
import com.stash.core.data.source.SourceReply
import com.stash.core.data.source.SourceSwitches
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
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
 *
 * A tag's radio ([tagged]) names recordings by id alone, so their names, years and tags are asked for too, many at a time.
 */
@Singleton
class ListenBrainzCandidates @Inject constructor(
    okHttpClient: OkHttpClient,
    appVersion: AppVersionProvider,
    cache: SourceCache,
    private val identities: SongIdentityDao,
    private val switches: SourceSwitches = SourceSwitches.AllOn,
) : CandidateProvider, TagSource {

    /** Test seams: the address and the pace. */
    internal var root: HttpUrl = ROOT.toHttpUrl()
    internal var gate = SourceGate("ListenBrainz", MIN_INTERVAL_MS)

    private val http by lazy {
        SourceHttp(okHttpClient, appVersion.catalogueUserAgent(), gate, cache.cache, KEPT) { switches.on(OutsideSource.LISTENBRAINZ) }
    }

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

    /**
     * The best known half of the songs people tagged with every one of [tags], and the rest when it is short. Each comes with
     * its own tags, so whoever asked can tell a song that is all of them from one tagged once by mistake.
     */
    override suspend fun tagged(tags: List<String>, years: IntRange?): List<TaggedSong>? {
        if (tags.isEmpty()) return emptyList()
        val known = tagRadio(tags, from = 50, to = 100) ?: return null
        val rest = if (known.size < FEW_RECORDINGS) tagRadio(tags, from = 0, to = 50).orEmpty() else emptyMap()
        val recordings = known + (rest - known.keys)
        var answered = recordings.isEmpty()
        val songs = recordings.entries.sortedByDescending { it.value }.take(MAX_RECORDINGS).chunked(RECORDINGS_AT_ONCE).flatMap { some ->
            val facts = recordings(some.map { it.key }) ?: return@flatMap emptyList()
            answered = true
            some.mapNotNull { (id, percent) -> (facts[id] as? JsonObject)?.let { song(it, percent / 100) } }
        }
        return songs.filter { years == null || it.year in years }.takeIf { answered }
    }

    /** `[ { recording_mbid, percent, … } ]`: the recordings with how well known each is, 0..100. Null: no answer. */
    private suspend fun tagRadio(tags: List<String>, from: Int, to: Int): Map<String, Double>? {
        val url = root.newBuilder().addPathSegments("1/lb-radio/tags")
            .apply { tags.forEach { addQueryParameter("tag", it) } }
            .addQueryParameter("operator", "AND")
            .addQueryParameter("pop_begin", from.toString())
            .addQueryParameter("pop_end", to.toString())
            .addQueryParameter("count", MAX_RECORDINGS.toString())
            .build()
        val list = json(url) as? JsonArray ?: return null
        return list.mapNotNull { el ->
            val o = el as? JsonObject
            o?.text("recording_mbid")?.let { it to ((o["percent"] as? JsonPrimitive)?.doubleOrNull ?: 0.0) }
        }.toMap()
    }

    /** `{ recording id: { recording, artist, release, tag } }` for [ids]. Null: no answer. */
    private suspend fun recordings(ids: List<String>): JsonObject? = json(
        root.newBuilder().addPathSegments("1/metadata/recording/")
            .addQueryParameter("recording_mbids", ids.joinToString(","))
            .addQueryParameter("inc", "artist tag release")
            .build(),
    ) as? JsonObject

    private suspend fun json(url: HttpUrl): JsonElement? = (http.get(url.toString(), TIMEOUT_MS) as? SourceReply.Answer)
        ?.takeIf { it.ok }?.let { runCatching { Json.parseToJsonElement(it.body) }.getOrNull() }

    private fun song(facts: JsonObject, known: Double): TaggedSong? {
        val recording = facts["recording"] as? JsonObject
        val tags = facts["tag"] as? JsonObject
        val release = facts["release"] as? JsonObject
        val years = listOfNotNull(
            recording?.text("first_release_date")?.take(4)?.toIntOrNull(), (release?.get("year") as? JsonPrimitive)?.intOrNull,
        )
        return TaggedSong(
            artist = (facts["artist"] as? JsonObject)?.text("name")?.takeIf { it.isNotBlank() } ?: return null,
            title = recording?.text("name")?.takeIf { it.isNotBlank() } ?: return null,
            tags = weighted(tags.votes("recording").ifEmpty { tags.votes("release_group") }),
            artistTags = weighted(tags.votes("artist")),
            year = years.minOrNull(),
            known = known.coerceIn(0.0, 1.0),
        )
    }

    private fun JsonObject?.votes(of: String): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for (el in (this?.get(of) as? JsonArray).orEmpty()) {
            val o = el as? JsonObject ?: continue
            val count = (o["count"] as? JsonPrimitive)?.intOrNull ?: 0
            // "trip hop" and "trip-hop" are the same voters twice.
            if (count > 0) o.text("tag")?.trim()?.lowercase()?.replace('-', ' ')?.let { out.merge(it, count, ::maxOf) }
        }
        return out
    }

    private fun weighted(votes: Map<String, Int>): List<LastFmTag> {
        val top = votes.values.maxOrNull() ?: return emptyList()
        return votes.map { (name, count) -> LastFmTag(name, count.toFloat() / top) }.sortedByDescending { it.weight }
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

        /** Fewer well known songs with a tag than this, and the others are asked for too. */
        const val FEW_RECORDINGS = 30
        const val MAX_RECORDINGS = 100

        /** What an address holds: their page takes a list of ids in it. */
        const val RECORDINGS_AT_ONCE = 25
        const val DAY_S = 24L * 60 * 60
        val KEPT = SourceFreshness(foundS = 7 * DAY_S, missingS = DAY_S)
    }
}
