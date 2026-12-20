package com.stash.core.data.lastfm

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.lastfm.TestLastFmKeys.BUILD_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.BUILD_SECRET
import com.stash.core.data.lastfm.TestLastFmKeys.OTHER_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.OTHER_SECRET
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_SECRET
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Which Last.fm key is in force (Smart Mix phase 1, docs/AUDITORIA_SMART_MIX.md commit 5): the listener's own, typed in
 * Settings and sealed with Android Keystore, over the build's. A change applies at once, a different key ends the
 * Last.fm session, and no value is ever printed.
 */
class LastFmCredentialsSourceTest {

    private val build = LastFmCredentials(
        apiKey = BUILD_KEY,
        apiSecret = BUILD_SECRET,
        extraReadApiKeys = listOf("extra"),
        proxyUrl = "https://proxy.example/lastfm",
        appVersion = "0.1.3",
    )
    private val noBuildKey = LastFmCredentials(apiKey = "", apiSecret = "")

    private var sessionsCleared = 0

    private fun source(store: LastFmUserKeyStore, buildCredentials: LastFmCredentials = build) =
        LastFmCredentialsSource(buildCredentials, store, clearSession = { sessionsCleared++ })

    @Test fun `the listener's key wins over the build's, which keeps its other settings`() = runTest {
        val source = source(FakeLastFmUserKeyStore(TestLastFmKeys.own()))

        val current = source.ready()

        assertThat(current.apiKey).isEqualTo(OWN_KEY)
        assertThat(current.apiSecret).isEqualTo(OWN_SECRET)
        assertThat(current.extraReadApiKeys).containsExactly("extra")
        assertThat(current.proxyUrl).isEqualTo("https://proxy.example/lastfm")
        assertThat(current.appVersion).isEqualTo("0.1.3")
        assertThat(source.origin.first()).isEqualTo(LastFmKeyOrigin.OWN)
    }

    @Test fun `without the listener's key the build's applies, and without either nothing is configured`() = runTest {
        val withBuild = source(FakeLastFmUserKeyStore())
        assertThat(withBuild.ready()).isEqualTo(build)
        assertThat(withBuild.origin.first()).isEqualTo(LastFmKeyOrigin.BUILD)
        assertThat(withBuild.configured.first()).isTrue()

        val neither = source(FakeLastFmUserKeyStore(), noBuildKey)
        assertThat(neither.ready().isConfigured).isFalse()
        assertThat(neither.origin.first()).isEqualTo(LastFmKeyOrigin.NONE)
        assertThat(neither.configured.first()).isFalse()
    }

    @Test fun `a key saved applies at once, without a restart`() = runTest {
        val store = FakeLastFmUserKeyStore()
        val source = source(store, noBuildKey)
        assertThat(source.current.isConfigured).isFalse()

        assertThat(source.saveOwnKey(OWN_KEY, OWN_SECRET)).isEqualTo(LastFmKeySave.SAVED)

        assertThat(source.current.apiKey).isEqualTo(OWN_KEY)
        assertThat(source.current.apiSecret).isEqualTo(OWN_SECRET)
        assertThat(source.configured.first()).isTrue()
        assertThat(source.origin.first()).isEqualTo(LastFmKeyOrigin.OWN)
        assertThat(store.saved.value).isEqualTo(TestLastFmKeys.own())
    }

    @Test fun `the spaces a paste brings are dropped`() = runTest {
        val source = source(FakeLastFmUserKeyStore())

        assertThat(source.saveOwnKey("  $OWN_KEY\n", "\t$OWN_SECRET ")).isEqualTo(LastFmKeySave.SAVED)

        assertThat(source.current.apiKey).isEqualTo(OWN_KEY)
        assertThat(source.current.apiSecret).isEqualTo(OWN_SECRET)
    }

    @Test fun `a different key ends the Last_fm session, a corrected secret for the same key keeps it`() = runTest {
        val source = source(FakeLastFmUserKeyStore())

        source.saveOwnKey(OWN_KEY, OTHER_SECRET)
        assertThat(sessionsCleared).isEqualTo(1) // from the build's key to the listener's

        source.saveOwnKey(OWN_KEY, OWN_SECRET)
        assertThat(sessionsCleared).isEqualTo(1) // same key, its secret corrected

        source.saveOwnKey(OTHER_KEY, OTHER_SECRET)
        assertThat(sessionsCleared).isEqualTo(2)
    }

    @Test fun `removing the listener's key brings back the build's and ends the session`() = runTest {
        val source = source(FakeLastFmUserKeyStore(TestLastFmKeys.own()))

        source.removeOwnKey()

        assertThat(source.current).isEqualTo(build)
        assertThat(source.origin.first()).isEqualTo(LastFmKeyOrigin.BUILD)
        assertThat(sessionsCleared).isEqualTo(1)
    }

    @Test fun `removing it from a build without a key leaves Last_fm unconfigured`() = runTest {
        val source = source(FakeLastFmUserKeyStore(TestLastFmKeys.own()), noBuildKey)

        source.removeOwnKey()

        assertThat(source.configured.first()).isFalse()
        assertThat(source.origin.first()).isEqualTo(LastFmKeyOrigin.NONE)
        assertThat(sessionsCleared).isEqualTo(1)
    }

    @Test fun `what is not shaped like a Last_fm key is refused and changes nothing`() = runTest {
        val store = FakeLastFmUserKeyStore()
        val source = source(store)
        val refused = listOf(
            "" to OWN_SECRET,
            OWN_KEY to "   ",
            "0123456789abcdef 0123456789abcdef" to OWN_SECRET,
            "short" to OWN_SECRET,
            OWN_KEY to "fedcba9876543210-fedcba9876543210",
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef0" to OWN_SECRET,
        )

        for ((key, secret) in refused) {
            assertThat(source.saveOwnKey(key, secret)).isEqualTo(LastFmKeySave.INVALID)
        }

        assertThat(store.saves).isEqualTo(0)
        assertThat(source.current).isEqualTo(build)
        assertThat(sessionsCleared).isEqualTo(0)
    }

    @Test fun `a key the phone cannot store fails and changes nothing`() = runTest {
        val store = FakeLastFmUserKeyStore().apply { failSaves = true }
        val source = source(store)

        assertThat(source.saveOwnKey(OWN_KEY, OWN_SECRET)).isEqualTo(LastFmKeySave.FAILED)

        assertThat(source.current).isEqualTo(build)
        assertThat(sessionsCleared).isEqualTo(0)
    }

    @Test fun `ready waits until the saved key has been read`() = runTest {
        val store = FakeLastFmUserKeyStore(loadedNow = false)
        val source = source(store, noBuildKey)

        val ready = async { source.ready() }
        runCurrent()
        assertThat(ready.isCompleted).isFalse()

        store.saved.value = TestLastFmKeys.own()
        store.loaded.complete(Unit)

        assertThat(ready.await().apiKey).isEqualTo(OWN_KEY)
    }

    @Test fun `no key or secret is ever printed`() = runTest {
        val source = source(FakeLastFmUserKeyStore(TestLastFmKeys.own()))
        val printed = listOf(
            TestLastFmKeys.own().toString(),
            source.toString(),
            source.ready().toString(),
        )

        for (line in printed) {
            assertThat(line).doesNotContain(OWN_KEY)
            assertThat(line).doesNotContain(OWN_SECRET)
            assertThat(line).doesNotContain(BUILD_SECRET)
        }
    }
}
