package com.stash.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceChoice
import com.stash.core.data.source.SourceSwitches
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sourcesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "outside_sources_preference",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Which outside sources may be asked, and "Local only". What is off is stored, so a source added later starts on. */
@Singleton
class SourcesPreference @Inject constructor(@ApplicationContext private val context: Context) : SourceSwitches {

    val choice: Flow<SourceChoice> = context.sourcesDataStore.data
        .map { SourceChoice(it[LOCAL_ONLY] ?: false, it[OFF].orEmpty().mapNotNullTo(HashSet()) { key -> OutsideSource.fromKey(key) }) }
        // A file that can't be read asks no one: the listener may have turned everything off.
        .catch { emit(SourceChoice(localOnly = true)) }
        .distinctUntilChanged()

    override suspend fun on(source: OutsideSource): Boolean = choice.first().on(source)

    suspend fun set(source: OutsideSource, on: Boolean) {
        context.sourcesDataStore.edit { it[OFF] = if (on) it[OFF].orEmpty() - source.key else it[OFF].orEmpty() + source.key }
    }

    suspend fun setLocalOnly(on: Boolean) {
        context.sourcesDataStore.edit { it[LOCAL_ONLY] = on }
    }

    private companion object {
        val LOCAL_ONLY = booleanPreferencesKey("local_only")
        val OFF = stringSetPreferencesKey("off")
    }
}
