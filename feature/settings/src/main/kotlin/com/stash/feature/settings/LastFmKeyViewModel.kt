package com.stash.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.ScrobbleStatusCount
import com.stash.core.data.db.entity.ScrobbleStatus
import com.stash.core.data.lastfm.LastFmCredentialsSource
import com.stash.core.data.lastfm.LastFmKeyOrigin
import com.stash.core.data.lastfm.LastFmKeySave
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * What Settings › Last.fm shows about the API key and about what Last.fm did with the listens.
 *
 * @property origin whose key is in force: the listener's own, the build's, or none.
 * @property sent listens Last.fm recorded.
 * @property rejected listens Last.fm refused or ignored (too old, an artist or track it ignores).
 * @property saving a typed key is being stored.
 * @property error why the last typed key was not saved, while the dialog is open; null otherwise.
 * @property saves how many keys were saved here: the dialog closes when it grows.
 */
data class LastFmKeyUiState(
    val origin: LastFmKeyOrigin = LastFmKeyOrigin.NONE,
    val sent: Int = 0,
    val rejected: Int = 0,
    val saving: Boolean = false,
    val error: LastFmKeySave? = null,
    val saves: Int = 0,
)

/**
 * The Last.fm API key in Settings (phase 1 of Smart Mix, docs/AUDITORIA_SMART_MIX.md, commit 5): add, change or
 * remove the listener's own key and secret ([LastFmCredentialsSource]), and the listens' tally by state
 * ([ListeningEventDao.scrobbleStatusCounts]). The values typed go straight to the store and are never kept here.
 */
@HiltViewModel
class LastFmKeyViewModel internal constructor(
    origin: Flow<LastFmKeyOrigin>,
    counts: Flow<List<ScrobbleStatusCount>>,
    private val saveKey: suspend (apiKey: String, apiSecret: String) -> LastFmKeySave,
    private val removeKey: suspend () -> Unit,
) : ViewModel() {

    @Inject
    constructor(credentials: LastFmCredentialsSource, listeningEventDao: ListeningEventDao) : this(
        origin = credentials.origin,
        counts = listeningEventDao.scrobbleStatusCounts(),
        saveKey = { key, secret -> credentials.saveOwnKey(key, secret) },
        removeKey = { credentials.removeOwnKey() },
    )

    private data class Local(val saving: Boolean = false, val error: LastFmKeySave? = null, val saves: Int = 0)

    private val local = MutableStateFlow(Local())

    val state: StateFlow<LastFmKeyUiState> = combine(
        origin,
        // A tally that cannot be read is no tally, never a broken card.
        counts.catch { emitAll(flowOf(emptyList())) }.onStart { emit(emptyList()) },
        local,
    ) { from, tally, l ->
        LastFmKeyUiState(
            origin = from,
            sent = tally.countOf(ScrobbleStatus.SENT),
            rejected = tally.countOf(ScrobbleStatus.REJECTED),
            saving = l.saving,
            error = l.error,
            saves = l.saves,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LastFmKeyUiState())

    fun save(apiKey: String, apiSecret: String) {
        if (local.value.saving) return
        local.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val outcome = try {
                saveKey(apiKey, apiSecret)
            } finally {
                local.update { it.copy(saving = false) }
            }
            local.update {
                if (outcome == LastFmKeySave.SAVED) it.copy(error = null, saves = it.saves + 1) else it.copy(error = outcome)
            }
        }
    }

    fun remove() {
        viewModelScope.launch { removeKey() }
    }

    /** The dialog closed: its error goes with it. */
    fun onDialogClosed() {
        local.update { it.copy(error = null) }
    }

    private fun List<ScrobbleStatusCount>.countOf(status: String): Int = firstOrNull { it.status == status }?.count ?: 0
}
