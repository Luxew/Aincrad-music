package com.stash.core.data.source

import com.stash.core.common.source.SourceGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/** What came of asking an outside source. */
sealed interface SourceReply {
    /** It answered: [code] is HTTP's, [body] its text (empty when it sent none). */
    data class Answer(val code: Int, val body: String, internal val waitMs: Long? = null) : SourceReply {
        val ok: Boolean get() = code in 200..299

        /** It answered that it has no such thing. */
        val missing: Boolean get() = code == 404
    }

    /** No answer: no network, a timeout, a connection cut short. */
    data class Unreachable(val error: Exception) : SourceReply

    /** Not asked: the source keeps failing and is left alone for now ([SourceGate]), or the listener switched it off. */
    data object Paused : SourceReply
}

/** How long a source's answers are kept, in seconds: what it [foundS], and its "no such thing" ([missingS], sooner to change). */
data class SourceFreshness(val foundS: Long, val missingS: Long)

/**
 * The GETs to one outside source: under the app's name, at the source's pace and with its cut-off ([gate]), each with its
 * own time limit, and its answers kept on the phone when [kept] says for how long.
 *
 * A kept answer costs the source nothing, so it is given even while the source is paused. What the source says about
 * keeping its answers (`Cache-Control`, `Expires`) goes before [kept]; server errors are never kept.
 *
 * With the source switched off ([allowed]) nothing is asked, as when it is paused: what is kept is still given.
 *
 * Nothing but the address asked for leaves the phone: no account, no listening history.
 */
class SourceHttp(
    client: OkHttpClient,
    private val userAgent: String,
    private val gate: SourceGate,
    cache: Cache? = null,
    kept: SourceFreshness? = null,
    private val allowed: suspend () -> Boolean = { true },
) {
    private val http: OkHttpClient = client.newBuilder()
        .cache(cache.takeIf { kept != null })
        .apply { if (cache != null && kept != null) addNetworkInterceptor(KeepFor(kept)) }
        .build()

    /** Reads the cache and nothing else, so what it doesn't have isn't logged as a failed request. */
    private val keptOnly: OkHttpClient? = cache?.takeIf { kept != null }?.let {
        OkHttpClient.Builder().cache(it).dispatcher(client.dispatcher).connectionPool(client.connectionPool).build()
    }

    /**
     * GET [url], giving up after [timeoutMs]. A reply that [again] picks is asked for again up to [retries] times,
     * [retryMs] later, or when the source asks if that is soon; each try waits its turn. Never throws but for a
     * cancellation, which also cancels the request.
     */
    suspend fun get(
        url: String,
        timeoutMs: Long,
        retries: Int = 0,
        retryMs: Long = 0L,
        again: (SourceReply) -> Boolean = { false },
    ): SourceReply {
        fromKept(url)?.let { return it }
        if (!allowed()) return SourceReply.Paused
        var tries = 0
        while (true) {
            if (!gate.turn()) return SourceReply.Paused
            val reply = ask(url, timeoutMs)
            val waitMs = (reply as? SourceReply.Answer)?.waitMs
            if (tries++ < retries && again(reply) && (waitMs ?: 0L) <= MAX_WAIT_MS) {
                delay(maxOf(retryMs, waitMs ?: 0L))
                continue
            }
            return reply.also(::note)
        }
    }

    private suspend fun fromKept(url: String): SourceReply.Answer? {
        val client = keptOnly ?: return null
        val request = Request.Builder().url(url).cacheControl(ONLY_KEPT).header("User-Agent", userAgent).build()
        return try {
            client.newCall(request).awaitReply { code, body, _ -> SourceReply.Answer(code, body) }
                .takeIf { it.ok || it.missing }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null // A cache that can't be read is no cache.
        }
    }

    private suspend fun ask(url: String, timeoutMs: Long): SourceReply = try {
        val call = http.newCall(Request.Builder().url(url).header("User-Agent", userAgent).build())
        call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
        call.awaitReply { code, body, retryAfter -> SourceReply.Answer(code, body, retryAfter?.toLongOrNull()?.times(1_000)) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SourceReply.Unreachable(e)
    }

    /** Tells the gate how the request went. */
    private fun note(reply: SourceReply) {
        when (reply) {
            is SourceReply.Answer -> when {
                reply.code == 429 -> gate.refused(reply.waitMs)
                reply.code >= 500 -> gate.failed(reply.waitMs)
                else -> gate.answered()
            }
            // The phone has no network: nothing says the source is failing.
            is SourceReply.Unreachable -> if (reply.error !is UnknownHostException && reply.error !is NoRouteToHostException) gate.failed()
            SourceReply.Paused -> Unit
        }
    }

    /**
     * Gives an answer that doesn't say how long it may be kept the source's own time. Redirects too: every listing of the
     * Cover Art Archive is one. A page that isn't JSON is a notice, not an answer ("down for maintenance"): not kept.
     */
    private class KeepFor(private val kept: SourceFreshness) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val response = chain.proceed(chain.request())
            val seconds = when (response.code) {
                200 -> if (response.header("Content-Type").orEmpty().contains("json")) kept.foundS else return response
                301, 302, 307, 308 -> kept.foundS
                404 -> kept.missingS
                else -> return response
            }
            if (SAYS_ITSELF.any { response.header(it) != null }) return response
            return response.newBuilder().header("Cache-Control", "public, max-age=$seconds").build()
        }
    }

    private companion object {
        val ONLY_KEPT: CacheControl = CacheControl.Builder().onlyIfCached().build()
        val SAYS_ITSELF = listOf("Cache-Control", "Expires", "Pragma")

        /** A source that asks for a longer wait than this isn't waited for: the request fails and the source is paused. */
        const val MAX_WAIT_MS = 10_000L
    }
}

/**
 * Runs the call on OkHttp's own thread and suspends until it answers: [read] gets the status, the body and the
 * `Retry-After` header. Cancelling the caller cancels the call and returns at once.
 */
private suspend fun <T> Call.awaitReply(read: (code: Int, body: String, retryAfter: String?) -> T): T =
    suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)

            override fun onResponse(call: Call, response: Response) = cont.resumeWith(
                runCatching { response.use { read(it.code, it.body?.string().orEmpty(), it.header("Retry-After")) } },
            )
        })
    }
