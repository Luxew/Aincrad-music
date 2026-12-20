package com.stash.core.data.lastfm

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_SECRET
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * The listener's own Last.fm key on disk ([EncryptedLastFmUserKeyStore]): only sealed bytes are written, the key comes
 * back after a restart, and a key that does not open reads as no key instead of breaking Settings.
 */
class EncryptedLastFmUserKeyStoreTest {

    @get:Rule val folder = TemporaryFolder()

    /** Stands in for Tink: reversible, and nothing of the plain text survives it. */
    private class ScramblingSealer : EncryptedLastFmUserKeyStore.Sealer {
        var opens = true
        override fun seal(plain: ByteArray): ByteArray = byteArrayOf(0x7F) + plain.map { (it.toInt() xor 0x5A).toByte() }.reversed()
        override fun open(sealed: ByteArray): ByteArray {
            check(opens) { "the Keystore lost its key" }
            check(sealed.first() == 0x7F.toByte())
            return sealed.drop(1).reversed().map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
    }

    private val sealer = ScramblingSealer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var file: File
    private lateinit var dataStore: DataStore<Preferences>

    @Before fun setUp() {
        file = File(folder.root, "lastfm_own_key.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
    }

    @After fun tearDown() {
        scope.cancel()
    }

    /** A store as the app opens it, here or after a restart: over the same file. */
    private suspend fun open(): EncryptedLastFmUserKeyStore =
        EncryptedLastFmUserKeyStore(dataStore, sealer, scope).also { it.awaitLoaded() }

    @Test fun `nothing saved reads as no key`() = runBlocking {
        assertThat(open().key.value).isNull()
    }

    @Test fun `a saved key comes back after a restart`() = runBlocking {
        open().save(TestLastFmKeys.own())

        assertThat(open().key.value).isEqualTo(TestLastFmKeys.own())
    }

    @Test fun `the file holds neither the key nor the secret in the clear`() = runBlocking {
        val store = open()
        store.save(TestLastFmKeys.own())

        val onDisk = String(file.readBytes(), Charsets.ISO_8859_1)
        assertThat(onDisk).doesNotContain(OWN_KEY)
        assertThat(onDisk).doesNotContain(OWN_SECRET)
        assertThat(onDisk).doesNotContain(OWN_KEY.uppercase())
    }

    @Test fun `a saved key shows at once`() = runBlocking {
        val store = open()

        store.save(TestLastFmKeys.own())

        assertThat(store.key.value).isEqualTo(TestLastFmKeys.own())
    }

    @Test fun `clearing forgets the key, now and after a restart`() = runBlocking {
        val store = open()
        store.save(TestLastFmKeys.own())

        store.clear()

        assertThat(store.key.value).isNull()
        assertThat(open().key.value).isNull()
    }

    @Test fun `a key that no longer opens reads as no key`() = runBlocking {
        open().save(TestLastFmKeys.own())
        sealer.opens = false

        assertThat(open().key.value).isNull()
    }

    @Test fun `a damaged entry reads as no key`() = runBlocking {
        dataStore.edit { it[stringPreferencesKey("sealed")] = "not base64 at all ✗" }

        assertThat(open().key.value).isNull()
    }

    @Test fun `the sealed text keeps both values and its version, and refuses what is not its own`() {
        val plain = EncryptedLastFmUserKeyStore.encode(TestLastFmKeys.own())

        assertThat(EncryptedLastFmUserKeyStore.decode(plain)).isEqualTo(TestLastFmKeys.own())
        assertThat(EncryptedLastFmUserKeyStore.decode("v2\n$OWN_KEY\n$OWN_SECRET".toByteArray())).isNull()
        assertThat(EncryptedLastFmUserKeyStore.decode("v1\n$OWN_KEY".toByteArray())).isNull()
        assertThat(EncryptedLastFmUserKeyStore.decode("v1\n$OWN_KEY\n$OWN_SECRET\nmore".toByteArray())).isNull()
        assertThat(EncryptedLastFmUserKeyStore.decode("v1\nbad key\n$OWN_SECRET".toByteArray())).isNull()
    }
}
