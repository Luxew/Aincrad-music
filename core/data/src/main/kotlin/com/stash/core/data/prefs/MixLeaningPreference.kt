package com.stash.core.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stash.core.data.smartmix.MixKind
import com.stash.core.data.smartmix.MixLeaning
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mixLeaningDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mix_leaning_preference",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** How far from what the listener knows each kind of mix goes ([MixLeaning]). The Genre Mixes share one. */
@Singleton
class MixLeaningPreference @Inject constructor(@ApplicationContext private val context: Context) {

    private fun key(kind: MixKind) = stringPreferencesKey("leaning_" + kind.key)

    /** What isn't stored, or can't be read, is balanced. */
    fun observe(kind: MixKind): Flow<MixLeaning> = context.mixLeaningDataStore.data
        .map { MixLeaning.fromKey(it[key(kind)]) }
        .catch { emit(MixLeaning.BALANCED) }
        .distinctUntilChanged()

    suspend fun current(kind: MixKind): MixLeaning = observe(kind).first()

    suspend fun set(kind: MixKind, leaning: MixLeaning) {
        context.mixLeaningDataStore.edit { it[key(kind)] = leaning.key }
    }
}
