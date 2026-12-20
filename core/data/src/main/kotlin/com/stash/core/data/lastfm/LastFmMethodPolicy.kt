package com.stash.core.data.lastfm

/**
 * The Last.fm API methods Aincrad Music sends (phase 1 of v0.2 Smart Mix: docs/SMART_MIX.md and
 * docs/AUDITORIA_SMART_MIX.md): connecting the account, scrobbling and Now Playing. Nothing else.
 *
 * Every other method fails in [LastFmApiClient] with [LastFmMethodBlockedException] before the response
 * cache or the network: the reads behind radios, mixes, tags, art, biographies, the Last.fm recap and
 * Your record's import, and `track.love`/`track.unlove`. Recommendations, metadata and statistics come
 * from the local history and open sources instead (later phases). The reads stay in the code until
 * phase 5 retires them, with their replacements tested.
 */
object LastFmMethodPolicy {

    /** The only methods sent: `auth.getToken`, `auth.getSession`, `track.scrobble` and `track.updateNowPlaying`. */
    val ALLOWED: Set<String> = setOf(
        "auth.getToken",
        "auth.getSession",
        "track.scrobble",
        "track.updateNowPlaying",
    )

    /** Whether [method] (as Last.fm names it, e.g. `track.scrobble`) may be sent. */
    fun allows(method: String): Boolean = method in ALLOWED

    /**
     * Whether Last.fm lookups may be sent (`track.getInfo` stands in for all of them): false. The features
     * built only on lookups ask this, through [LastFmCredentials.canRead], so they are not offered at all
     * rather than offered and failing.
     */
    val readsAllowed: Boolean get() = allows("track.getInfo")

    /** Whether hearts are mirrored to Last.fm as loves (`track.love`): false, so Last.fm is no like destination. */
    val lovesAllowed: Boolean get() = allows("track.love")
}
