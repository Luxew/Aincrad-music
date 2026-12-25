package com.stash.core.data.musicbrainz

import com.stash.core.common.AppVersionProvider
import com.stash.core.common.catalogueUserAgent
import com.stash.core.common.source.SourceGate
import com.stash.core.data.source.SourceCache
import com.stash.core.data.source.SourceFreshness
import com.stash.core.data.source.SourceHttp
import com.stash.core.data.source.SourceReply
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Client-direct MusicBrainz client. No proxy: MusicBrainz rate-limits per IP
 * with no API key, so per-device residential IPs are naturally compliant.
 *
 * Its rule is one request a second from one address, and past it every request is
 * turned down, not only the extra ones (its rate limiting page, read 2026-12-25).
 * [SourceGate] keeps every caller in the app to that, and stops asking for a while
 * when MusicBrainz is down. Answers are kept for [KEPT]: it asks apps not to poll
 * for changes.
 */
@Singleton
class MusicBrainzClientImpl @Inject constructor(
    okHttpClient: OkHttpClient,
    appVersion: AppVersionProvider,
    cache: SourceCache,
) : MusicBrainzClient {
    private val json = Json { ignoreUnknownKeys = true }

    /** Test seams: the server, the pace, and the wait before retrying a 503. */
    internal var base: String = BASE
    internal var gate = SourceGate("MusicBrainz", MIN_INTERVAL_MS)
    internal var busyRetryMs: Long = BUSY_RETRY_MS

    private val http by lazy { SourceHttp(okHttpClient, appVersion.catalogueUserAgent(), gate, cache.cache, KEPT) }

    override suspend fun lookupUrlRels(mbid: String): JsonObject? = getQuick("artist/$mbid?inc=url-rels&fmt=json")

    override suspend fun searchByName(name: String): JsonObject? {
        val query = URLEncoder.encode("artist:\"${escapeLucene(name)}\"", "UTF-8")
        val body = getQuick("artist?query=$query&fmt=json") ?: return null
        val mbid = runCatching { certainArtist(body) }.getOrNull() ?: return null
        return lookupUrlRels(mbid)
    }

    /** The first hit's MBID, when it is a person or a group and MusicBrainz is all but sure of it. */
    private fun certainArtist(search: JsonObject): String? {
        val first = search["artists"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val score = first["score"]?.jsonPrimitive?.int ?: return null
        val type = first["type"]?.jsonPrimitive?.content
        if (score < 95 || type !in setOf("Person", "Group")) return null
        return first["id"]?.jsonPrimitive?.content
    }

    override suspend fun searchRecordingsByIsrc(isrc: String): JsonObject? =
        getOrNull("recording?query=${URLEncoder.encode("isrc:${escapeLucene(isrc)}", "UTF-8")}&limit=$SEARCH_LIMIT&fmt=json")

    override suspend fun searchReleaseGroups(artist: String, album: String): JsonObject? {
        val query = "releasegroup:\"${escapeLucene(album)}\" AND artist:\"${escapeLucene(artist)}\""
        return getOrNull("release-group?query=${URLEncoder.encode(query, "UTF-8")}&limit=$SEARCH_LIMIT&fmt=json")
    }

    override suspend fun searchReleases(artist: String, album: String): JsonObject? {
        val query = "release:\"${escapeLucene(album)}\" AND artist:\"${escapeLucene(artist)}\""
        return getOrNull("release?query=${URLEncoder.encode(query, "UTF-8")}&limit=$SEARCH_LIMIT&fmt=json")
    }

    override suspend fun browseReleases(releaseGroupId: String): JsonObject? =
        getOrNull("release?release-group=$releaseGroupId&status=official&inc=media+url-rels&limit=100&fmt=json")

    override suspend fun releaseGroupUrlRels(releaseGroupId: String): JsonObject? =
        getOrNull("release-group/$releaseGroupId?inc=url-rels&fmt=json")

    override suspend fun releaseUrlRels(releaseId: String): JsonObject? =
        getOrNull("release/$releaseId?inc=url-rels&fmt=json")

    override suspend fun searchArtists(name: String): JsonObject? =
        getOrNull("artist?query=${URLEncoder.encode("artist:\"${escapeLucene(name)}\"", "UTF-8")}&limit=5&fmt=json")

    override suspend fun searchArtistsByIds(mbids: List<String>): JsonObject? =
        getOrNull("artist?query=${URLEncoder.encode("arid:(${mbids.joinToString(" OR ")})", "UTF-8")}&limit=100&fmt=json")

    override suspend fun artistRels(mbid: String): JsonObject? =
        getOrNull("artist/$mbid?inc=artist-rels&fmt=json")

    override suspend fun searchRecordings(query: String, limit: Int): JsonObject? =
        getOrNull("recording?query=${URLEncoder.encode(query, "UTF-8")}&limit=$limit&fmt=json")

    /**
     * GET [path] for a lookup that can wait, null on failure.
     *
     * - A 503 is MusicBrainz over its per-IP rate limit, or busy: retried after [busyRetryMs], up to
     *   [BUSY_RETRIES] times, instead of failing the whole lookup.
     * - The call cancels with its caller: the lookup is cancelled on every skip to another album. A
     *   cancellation is rethrown, never read as a failure, which would hold the album back.
     */
    private suspend fun getOrNull(path: String): JsonObject? = read(
        http.get("$base$path", LOOKUP_TIMEOUT_MS, retries = BUSY_RETRIES, retryMs = busyRetryMs) { it is SourceReply.Answer && it.code == 503 },
    )

    /** GET [path] for something on screen now: a shorter wait and no second try; null on failure. */
    private suspend fun getQuick(path: String): JsonObject? = read(http.get("$base$path", QUICK_TIMEOUT_MS))

    private fun read(reply: SourceReply): JsonObject? =
        (reply as? SourceReply.Answer)?.takeIf { it.ok }
            ?.let { runCatching { json.parseToJsonElement(it.body).jsonObject }.getOrNull() }

    private companion object {
        const val BASE = "https://musicbrainz.org/ws/2/"
        /** MusicBrainz answers in 1-7 s on a good day. */
        const val QUICK_TIMEOUT_MS = 5_000L
        /** A search was measured at up to 8 s (2026-10-24). */
        const val LOOKUP_TIMEOUT_MS = 15_000L
        /** 503s retried before a lookup call gives up, and the wait before each. */
        const val BUSY_RETRIES = 2
        const val BUSY_RETRY_MS = 2_000L
        /** One a second is the limit: a tenth more, since what counts is when they arrive, not when they leave. */
        const val MIN_INTERVAL_MS = 1_100L
        /** Names, links and dates hardly change; an entry that isn't there may be added any day. */
        val KEPT = SourceFreshness(foundS = 7L * 24 * 3_600, missingS = 24L * 3_600)
        /**
         * Results per search. An album named like its artist is crowded: "The Beatles" by The Beatles
         * ranks the White Album 14th, behind a dozen one-release compilations all scored 100.
         */
        const val SEARCH_LIMIT = 50
    }
}
