package com.stash.core.data.lastfm

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The listener's own Last.fm key, kept in memory. [loaded] starts complete unless [loadedNow] is false, to play the
 * moment at startup before the sealed key has been read.
 */
internal class FakeLastFmUserKeyStore(
    initial: LastFmUserKey? = null,
    loadedNow: Boolean = true,
) : LastFmUserKeyStore {
    val saved = MutableStateFlow(initial)
    override val key: StateFlow<LastFmUserKey?> = saved

    val loaded = CompletableDeferred<Unit>().apply { if (loadedNow) complete(Unit) }

    /** The next saves fail, as a Keystore or a disk that does not answer. */
    var failSaves = false
    var saves = 0
        private set

    override suspend fun awaitLoaded() = loaded.await()

    override suspend fun save(key: LastFmUserKey) {
        if (failSaves) throw java.io.IOException("the disk is full")
        saves++
        saved.value = key
    }

    override suspend fun clear() {
        saved.value = null
    }
}

/** Keys in Last.fm's shape (32 hexadecimal characters), as test values. */
internal object TestLastFmKeys {
    const val BUILD_KEY = "b0000000000000000000000000000001"
    const val BUILD_SECRET = "b00000000000000000000000000000s1"
    const val OWN_KEY = "0123456789abcdef0123456789abcdef"
    const val OWN_SECRET = "fedcba9876543210fedcba9876543210"
    const val OTHER_KEY = "aaaaaaaaaaaaaaaa1111111111111111"
    const val OTHER_SECRET = "bbbbbbbbbbbbbbbb2222222222222222"

    fun own(): LastFmUserKey = LastFmUserKey.of(OWN_KEY, OWN_SECRET)!!
}
