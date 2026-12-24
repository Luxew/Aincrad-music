package com.stash.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.phoneCopyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "phone_copy_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** What the copies in the phone's Music folder are. */
enum class PhoneCopyFormat {
    /** The download as it is. */
    ORIGINAL,

    /** MP3 at 320 kbps, for the players and cars that take little else. A download that is an MP3 is copied as it is. */
    MP3,
}

/** Settings › Library & storage › Other players: what is copied to the phone's Music folder. */
interface PhoneCopyPreference {
    /** New downloads are copied too. Off until the listener turns it on. */
    val saveNewDownloads: Flow<Boolean>

    suspend fun setSaveNewDownloads(on: Boolean)

    /** Of the copies made from now on; the ones already there stay as they are. */
    val format: Flow<PhoneCopyFormat>

    suspend fun setFormat(format: PhoneCopyFormat)

    /**
     * The library ([com.stash.core.data.db.LibrarySwaps.count]) whose downloads were noted as already here when the
     * switch was turned on; null before the first time. A restore swaps the library, and its downloads aren't new either.
     */
    suspend fun notedLibrary(): Long?

    suspend fun setNotedLibrary(count: Long)
}

@Singleton
class PhoneCopyPreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhoneCopyPreference {
    private val saveNewKey = booleanPreferencesKey("save_new_downloads")
    private val notedLibraryKey = longPreferencesKey("noted_library")
    private val formatKey = stringPreferencesKey("format")

    override val saveNewDownloads: Flow<Boolean> =
        context.phoneCopyDataStore.data.map { it[saveNewKey] ?: false }.distinctUntilChanged()

    override suspend fun setSaveNewDownloads(on: Boolean) {
        context.phoneCopyDataStore.edit { it[saveNewKey] = on }
    }

    override val format: Flow<PhoneCopyFormat> = context.phoneCopyDataStore.data
        .map { saved -> PhoneCopyFormat.entries.firstOrNull { it.name == saved[formatKey] } ?: PhoneCopyFormat.ORIGINAL }
        .distinctUntilChanged()

    override suspend fun setFormat(format: PhoneCopyFormat) {
        context.phoneCopyDataStore.edit { it[formatKey] = format.name }
    }

    override suspend fun notedLibrary(): Long? = context.phoneCopyDataStore.data.first()[notedLibraryKey]

    override suspend fun setNotedLibrary(count: Long) {
        context.phoneCopyDataStore.edit { it[notedLibraryKey] = count }
    }
}
