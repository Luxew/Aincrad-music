package com.stash.core.data.listening

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.listeningHabitsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "listening_habits",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Whether the app shows habits: the streak of listening days and the hours the music plays at (Home, Your listening and
 * the recap). Off until the listener turns it on, here or from Your listening (docs/SMART_MIX.md: "Rachas y horarios,
 * solo si el usuario los activa"). Only what is shown changes: the listens keep their time either way. A failed read
 * means off.
 */
@Singleton
class ListeningHabitsPreference @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val shownKey = booleanPreferencesKey("streaks_and_hours")

    val shown: Flow<Boolean> = context.listeningHabitsDataStore.data
        .map { it[shownKey] ?: false }
        .distinctUntilChanged()
        .catch { emit(false) }

    suspend fun setShown(shown: Boolean) {
        context.listeningHabitsDataStore.edit { it[shownKey] = shown }
    }
}
