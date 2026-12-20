package com.stash.core.data.lastfm

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stash.core.auth.crypto.TinkEncryptionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The listener's own Last.fm API key and shared secret, typed in Settings › Last.fm (phase 1 of Smart Mix,
 * docs/AUDITORIA_SMART_MIX.md, commit 5). With it the public build carries no secret: nothing goes through Git, the
 * CI or the APK.
 *
 * Never printed: [toString] names neither value, so a log, crash report or debugger line that shows one shows nothing.
 */
class LastFmUserKey private constructor(val apiKey: String, val apiSecret: String) {

    override fun equals(other: Any?): Boolean =
        other is LastFmUserKey && other.apiKey == apiKey && other.apiSecret == apiSecret

    override fun hashCode(): Int = 31 * apiKey.hashCode() + apiSecret.hashCode()

    override fun toString(): String = "LastFmUserKey(██)"

    companion object {
        /**
         * Last.fm's keys and secrets are 32 hexadecimal characters. Any run of 16 to 64 letters and digits passes, so
         * a key Last.fm issues in another shape still saves; Last.fm itself says whether it is valid when connecting.
         */
        private val SHAPE = Regex("[A-Za-z0-9]{16,64}")

        /** The key as typed, without the spaces a paste brings; null unless both look like a Last.fm key. */
        fun of(apiKey: String, apiSecret: String): LastFmUserKey? {
            val key = apiKey.trim()
            val secret = apiSecret.trim()
            if (!SHAPE.matches(key) || !SHAPE.matches(secret)) return null
            return LastFmUserKey(key, secret)
        }
    }
}

/** Where the listener's own Last.fm key is kept. */
interface LastFmUserKeyStore {
    /** The saved key; null when there is none, and until [awaitLoaded] returns. */
    val key: StateFlow<LastFmUserKey?>

    /** Returns once the saved key has been read, or found absent or unreadable. */
    suspend fun awaitLoaded()

    suspend fun save(key: LastFmUserKey)

    suspend fun clear()
}

private val Context.lastFmOwnKeyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lastfm_own_key",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * The key sealed with Tink (AES-256-GCM) under a master key in Android Keystore ([TinkEncryptionManager], the same
 * keyset as the app's sign-ins), in its own DataStore. Only the sealed bytes are written; the file is left out of
 * Android's backups and device transfers (data_extraction_rules.xml; allowBackup is off before Android 12) and of the
 * app's own backup (DatabaseBackupManager), and a copy would not open on another phone anyway.
 *
 * A saved key that does not open (the Keystore lost its key, or the file was damaged) reads as no key: the listener
 * types it again. Nothing here logs a value, only that a key could not be read.
 */
@Singleton
class EncryptedLastFmUserKeyStore internal constructor(
    private val store: DataStore<Preferences>,
    private val sealer: Sealer,
    scope: CoroutineScope,
) : LastFmUserKeyStore {

    @Inject
    constructor(@ApplicationContext context: Context, tink: TinkEncryptionManager) :
        this(context.lastFmOwnKeyDataStore, TinkSealer(tink), CoroutineScope(SupervisorJob() + Dispatchers.IO))

    /** The encryption, a seam for tests. */
    interface Sealer {
        fun seal(plain: ByteArray): ByteArray
        fun open(sealed: ByteArray): ByteArray
    }

    private class TinkSealer(private val tink: TinkEncryptionManager) : Sealer {
        override fun seal(plain: ByteArray): ByteArray = tink.encrypt(plain)
        override fun open(sealed: ByteArray): ByteArray = tink.decrypt(sealed)
    }

    private val current = MutableStateFlow<LastFmUserKey?>(null)
    override val key: StateFlow<LastFmUserKey?> = current.asStateFlow()

    private val loaded = CompletableDeferred<Unit>()
    private val writes = Mutex()

    init {
        scope.launch {
            try {
                current.value = read()
            } finally {
                loaded.complete(Unit)
            }
        }
    }

    override suspend fun awaitLoaded() = loaded.await()

    override suspend fun save(key: LastFmUserKey) {
        awaitLoaded()
        writes.withLock {
            val sealed = sealer.seal(encode(key))
            store.edit { it[SEALED] = Base64.getEncoder().encodeToString(sealed) }
            current.value = key
        }
    }

    override suspend fun clear() {
        awaitLoaded()
        writes.withLock {
            store.edit { it.remove(SEALED) }
            current.value = null
        }
    }

    private suspend fun read(): LastFmUserKey? = try {
        store.data.first()[SEALED]?.let { decode(sealer.open(Base64.getDecoder().decode(it))) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The exception's class only: a message could quote what it failed on.
        Log.w(TAG, "the saved Last.fm key could not be read (${e.javaClass.simpleName}); it must be typed again")
        null
    }

    internal companion object {
        private const val TAG = "LastFmUserKeyStore"
        private val SEALED = stringPreferencesKey("sealed")
        private const val VERSION = "v1"

        /** Both values are letters and digits ([LastFmUserKey.of]), so a newline separates them safely. */
        fun encode(key: LastFmUserKey): ByteArray = "$VERSION\n${key.apiKey}\n${key.apiSecret}".toByteArray(Charsets.UTF_8)

        fun decode(plain: ByteArray): LastFmUserKey? {
            val parts = String(plain, Charsets.UTF_8).split('\n')
            if (parts.size != 3 || parts[0] != VERSION) return null
            return LastFmUserKey.of(parts[1], parts[2])
        }
    }
}
