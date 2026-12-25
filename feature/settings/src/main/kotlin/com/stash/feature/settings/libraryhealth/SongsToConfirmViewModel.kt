package com.stash.feature.settings.libraryhealth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.data.identity.SongDoubt
import com.stash.core.data.identity.SongIdentities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SongsToConfirmState(val loading: Boolean = true, val songs: List<SongDoubt> = emptyList())

/**
 * Library Health → Songs to confirm: the songs MusicBrainz lists under more than one artist or recording that fits, for
 * the listener to say which each one is. A song leaves the list as soon as it is answered.
 */
@HiltViewModel
class SongsToConfirmViewModel @Inject constructor(private val identities: SongIdentities) : ViewModel() {

    val state: StateFlow<SongsToConfirmState> = identities.toConfirm
        .map { SongsToConfirmState(loading = false, songs = it) }
        .catch { e ->
            Log.w(TAG, "couldn't read the songs to confirm", e)
            emit(SongsToConfirmState(loading = false))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(KEEP_MS), SongsToConfirmState())

    /** [trackId] is [recordingId]. */
    fun confirm(trackId: Long, recordingId: String) = write { identities.confirm(trackId, recordingId) }

    /** [trackId] is none of the ones offered. */
    fun noneOfThese(trackId: Long) = write { identities.noneOfThese(trackId) }

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "couldn't keep the answer; the song stays on the list", e)
            }
        }
    }

    private companion object {
        const val TAG = "SongsToConfirm"
        const val KEEP_MS = 5_000L
    }
}
