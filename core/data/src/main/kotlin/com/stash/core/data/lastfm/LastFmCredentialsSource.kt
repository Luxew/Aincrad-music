package com.stash.core.data.lastfm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Where the Last.fm key in force comes from. */
enum class LastFmKeyOrigin {
    /** Typed in Settings › Last.fm, sealed with Android Keystore on this phone. */
    OWN,

    /** Built in (`lastfm.apiKey` and `lastfm.apiSecret` in local.properties, or the matching environment variables). */
    BUILD,

    /** Neither: Last.fm cannot be connected until the listener adds a key. */
    NONE,
}

/** What became of a key typed in Settings. */
enum class LastFmKeySave {
    SAVED,

    /** Not the shape of a Last.fm key and secret ([LastFmUserKey.of]); nothing changed. */
    INVALID,

    /** It could not be stored (the Keystore or the disk failed); nothing changed. */
    FAILED,
}

/**
 * The Last.fm credentials in force (phase 1 of Smart Mix, docs/AUDITORIA_SMART_MIX.md, commit 5): the key and secret
 * the listener typed in Settings, sealed with Android Keystore ([LastFmUserKeyStore]), and failing that the build's
 * ([LastFmCredentials] from BuildConfig, kept as it is). The build's extra read keys, proxy and version are kept
 * either way; Aincrad Music sends no read anyway ([LastFmMethodPolicy]).
 *
 * Read for every request ([LastFmApiClient]), so a key saved or removed applies at once, without a restart.
 *
 * A Last.fm session belongs to the API key it was made with: when the key in force changes, the session is cleared
 * and the listener connects again. A secret corrected for the same key keeps it.
 */
@Singleton
class LastFmCredentialsSource internal constructor(
    private val build: LastFmCredentials,
    private val store: LastFmUserKeyStore,
    private val clearSession: suspend () -> Unit,
) {
    @Inject
    constructor(build: LastFmCredentials, store: LastFmUserKeyStore, session: LastFmSessionPreference) :
        this(build, store, { session.clear() })

    private val changes = Mutex()

    /** The credentials in force now. Until the saved key has been read, the build's ([ready] waits for it). */
    val current: LastFmCredentials get() = resolve(build, store.key.value)

    /** [current], once the saved key has been read: what a scrobble or Now Playing must be signed with. */
    suspend fun ready(): LastFmCredentials {
        store.awaitLoaded()
        return current
    }

    /** Whether a key and its secret are in force, so Last.fm can be connected. */
    val configured: Flow<Boolean> = store.key.map { resolve(build, it).isConfigured }.distinctUntilChanged()

    val origin: Flow<LastFmKeyOrigin> = store.key.map { originOf(build, it) }.distinctUntilChanged()

    /** Saves the listener's own key over the build's. */
    suspend fun saveOwnKey(apiKey: String, apiSecret: String): LastFmKeySave {
        val key = LastFmUserKey.of(apiKey, apiSecret) ?: return LastFmKeySave.INVALID
        return changes.withLock {
            val before = ready()
            try {
                store.save(key)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withLock LastFmKeySave.FAILED
            }
            if (current.apiKey != before.apiKey) clearSession()
            LastFmKeySave.SAVED
        }
    }

    /** Forgets the listener's own key; the build's applies again, if there is one. */
    suspend fun removeOwnKey() {
        changes.withLock {
            val before = ready()
            store.clear()
            if (current.apiKey != before.apiKey) clearSession()
        }
    }

    /** Names no value, like [LastFmCredentials.toString]. */
    override fun toString(): String = "LastFmCredentialsSource(${originOf(build, store.key.value)})"

    internal companion object {
        /** The listener's key wins over the build's; with neither, the build's (blank) is kept, so nothing is sent. */
        fun resolve(build: LastFmCredentials, own: LastFmUserKey?): LastFmCredentials =
            if (own == null) build else build.copy(apiKey = own.apiKey, apiSecret = own.apiSecret)

        fun originOf(build: LastFmCredentials, own: LastFmUserKey?): LastFmKeyOrigin = when {
            own != null -> LastFmKeyOrigin.OWN
            build.isConfigured -> LastFmKeyOrigin.BUILD
            else -> LastFmKeyOrigin.NONE
        }

        /** Fixed credentials, no store (tests of the classes that read them). */
        fun fixed(credentials: LastFmCredentials): LastFmCredentialsSource =
            LastFmCredentialsSource(credentials, NoOwnKey, clearSession = {})

        private object NoOwnKey : LastFmUserKeyStore {
            override val key: StateFlow<LastFmUserKey?> = MutableStateFlow(null)
            override suspend fun awaitLoaded() = Unit
            override suspend fun save(key: LastFmUserKey) = error("fixed credentials")
            override suspend fun clear() = Unit
        }
    }
}
