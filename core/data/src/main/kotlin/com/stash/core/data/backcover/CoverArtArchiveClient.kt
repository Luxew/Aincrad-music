package com.stash.core.data.backcover

import android.util.Log
import com.stash.core.common.AppVersionProvider
import com.stash.core.common.catalogueUserAgent
import com.stash.core.common.source.SourceGate
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceCache
import com.stash.core.data.source.SourceFreshness
import com.stash.core.data.source.SourceHttp
import com.stash.core.data.source.SourceReply
import com.stash.core.data.source.SourceSwitches
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/** One image of a Cover Art Archive listing: its types ("Front", "Back", "Booklet"...) and 1200px URL. */
data class CaaImage(
    val types: List<String>,
    val front: Boolean,
    val back: Boolean,
    val url: String,
)

/**
 * A Cover Art Archive listing. For a release group, [releaseMbid] is the release its cover comes
 * from (the album's main edition) and [images] holds only that cover.
 */
data class CaaListing(val images: List<CaaImage>, val releaseMbid: String?) {
    companion object {
        /** The archive has no art for it (404). */
        val NONE = CaaListing(emptyList(), null)
    }
}

/**
 * The Cover Art Archive (coverartarchive.org): MusicBrainz's scans, no key. It publishes no figure for its rate limit,
 * only that a 503 means it was passed (its API page, read 2026-12-25).
 */
interface CoverArtArchiveClient {
    /** A release's images; [CaaListing.NONE] when it has none, null on failure. */
    suspend fun release(mbid: String): CaaListing?

    /** A release group's cover and the release it comes from; [CaaListing.NONE] when it has none, null on failure. */
    suspend fun releaseGroup(mbid: String): CaaListing?
}

@Singleton
class CoverArtArchiveClientImpl @Inject constructor(
    okHttpClient: OkHttpClient,
    appVersion: AppVersionProvider,
    cache: SourceCache,
    private val switches: SourceSwitches = SourceSwitches.AllOn,
) : CoverArtArchiveClient {
    private val http by lazy {
        SourceHttp(okHttpClient, appVersion.catalogueUserAgent(), gate, cache.cache, KEPT) { switches.on(OutsideSource.COVER_ART_ARCHIVE) }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Test seam: the server. */
    internal var base: String = BASE

    /** Test seam: the wait before another try. */
    internal var retryMs: Long = RETRY_MS

    /** Test seam: the pace and the cut-off. */
    internal var gate = SourceGate("Cover Art Archive", MIN_INTERVAL_MS, FAILURES_TO_PAUSE)

    override suspend fun release(mbid: String): CaaListing? = listing("release/$mbid")

    override suspend fun releaseGroup(mbid: String): CaaListing? = listing("release-group/$mbid")

    /**
     * A listing, [CaaListing.NONE] on a 404, null on any other failure. A 5xx or a network failure
     * (archive.org, where every listing is redirected, answers a 500 now and then and the same
     * call a second later: measured 2026-10-25) is tried again after [retryMs], up to [RETRIES]
     * times. The call cancels with its caller, so a lookup that has its answer stops
     * waiting on slower listings; a cancellation is rethrown.
     */
    private suspend fun listing(path: String): CaaListing? {
        val reply = http.get("$base$path", CALL_TIMEOUT_MS, RETRIES, retryMs) {
            it is SourceReply.Unreachable || (it is SourceReply.Answer && it.code >= 500)
        }
        when (reply) {
            is SourceReply.Answer -> when {
                reply.missing -> return CaaListing.NONE
                reply.ok -> return runCatching { parseCaaListing(json.parseToJsonElement(reply.body).jsonObject) }.getOrNull()
                else -> Log.w(TAG, "$path: HTTP ${reply.code}")
            }
            is SourceReply.Unreachable -> Log.w(TAG, "$path: ${reply.error.javaClass.simpleName}")
            SourceReply.Paused -> Unit
        }
        return null
    }

    private companion object {
        const val BASE = "https://coverartarchive.org/"

        // The archive redirects every listing to archive.org: 1-3 s measured (2026-10-24), but 4-15 s
        // for the listings that answered on a bad day (good kid, m.A.A.d city, 2026-10-31). A shorter
        // limit cuts those off, and each retry is just as slow, so a listing that would come never does.
        const val CALL_TIMEOUT_MS = 25_000L

        /** No figure is published; a lookup asks for several listings at once, so they are only kept from leaving together. */
        const val MIN_INTERVAL_MS = 100L

        /** More than the usual: single listings time out on a day when the rest answer. */
        const val FAILURES_TO_PAUSE = 5

        /** A listing hardly changes once its scans are up; an album without any may get them any day. */
        val KEPT = SourceFreshness(foundS = 7L * 24 * 3_600, missingS = 24L * 3_600)
        const val RETRIES = 2
        const val RETRY_MS = 1_000L
        const val TAG = "BackCover"
    }
}

/**
 * A listing's images, each at its 1200px thumbnail (the original when it has none: an old upload),
 * on https: the archive hands out http URLs, which Android refuses.
 */
internal fun parseCaaListing(body: JsonObject): CaaListing {
    val images = body["images"]?.jsonArray.orEmpty().mapNotNull { el ->
        val img = el.jsonObject
        val thumbs = img["thumbnails"] as? JsonObject
        val url = (thumbs?.get("1200") ?: thumbs?.get("large") ?: img["image"])
            ?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        CaaImage(
            types = img["types"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content },
            front = img["front"]?.jsonPrimitive?.booleanOrNull == true,
            back = img["back"]?.jsonPrimitive?.booleanOrNull == true,
            url = url.replaceFirst("http://", "https://"),
        )
    }
    val release = body["release"]?.jsonPrimitive?.content?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    return CaaListing(images, release)
}
