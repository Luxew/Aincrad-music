package com.stash.feature.home.mixes

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.smartmix.MixKey
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.SmartMix
import com.stash.core.data.smartmix.SmartMixWorker
import com.stash.core.media.PlayerRepository
import com.stash.core.model.PlaybackSource
import com.stash.feature.home.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The mixes Aincrad makes on the phone ([MixRepository]), for Home's rail and Status' My Taste card: play one, make it
 * again, go back to the one before, hide it from Home.
 */
@HiltViewModel
class SmartMixesViewModel internal constructor(
    private val repository: MixRepository,
    private val music: MusicRepository,
    private val playlists: PlaylistDao,
    private val player: PlayerRepository,
    /** Makes one again and waits: whether there was enough to make it. */
    private val remake: suspend (MixKey) -> Boolean,
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        repository: MixRepository,
        music: MusicRepository,
        playlists: PlaylistDao,
        player: PlayerRepository,
    ) : this(repository, music, playlists, player, { SmartMixWorker.renew(context, it) })

    /** One line for a toast: [text] with the mix's name in it. */
    data class Message(@StringRes val text: Int, val mix: String)

    val mixes: StateFlow<List<SmartMix>> = repository.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _making = MutableStateFlow<Set<MixKey>>(emptySet())

    /** The ones being made again because the listener asked. */
    val making: StateFlow<Set<MixKey>> = _making.asStateFlow()

    private val _messages = MutableSharedFlow<Message>(extraBufferCapacity = 4)
    val messages: SharedFlow<Message> = _messages.asSharedFlow()

    fun play(mix: SmartMix, shuffle: Boolean = false) {
        viewModelScope.launch {
            val tracks = music.getTracksByPlaylist(mix.playlistId).first()
            if (tracks.isEmpty()) return@launch
            player.setQueue(if (shuffle) tracks.shuffled() else tracks, startIndex = 0, source = PlaybackSource.Playlist(mix.playlistId, mix.name))
        }
    }

    fun renew(mix: SmartMix) {
        if (mix.key in _making.value) return
        _making.value += mix.key
        viewModelScope.launch {
            try {
                val made = remake(mix.key)
                _messages.emit(Message(if (made) R.string.home_smart_made else R.string.home_smart_not_made, mix.name))
            } finally {
                _making.value -= mix.key
            }
        }
    }

    fun showEarlier(mix: SmartMix) = showOther(mix, later = false)

    fun showLater(mix: SmartMix) = showOther(mix, later = true)

    private fun showOther(mix: SmartMix, later: Boolean) {
        viewModelScope.launch {
            val shown = repository.showOther(mix.key, later)
            _messages.emit(Message(if (shown) R.string.home_smart_changed else R.string.home_smart_gone, mix.name))
        }
    }

    fun hideFromHome(mix: SmartMix) {
        viewModelScope.launch { playlists.setHomeVisibility(mix.playlistId, hidden = true, pinnedAt = null) }
    }
}
