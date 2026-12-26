package com.stash.feature.home.mixes

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.data.prefs.MixLeaningPreference
import com.stash.core.data.repository.MusicRepository
import com.stash.core.data.smartmix.MixIdea
import com.stash.core.data.smartmix.MixKey
import com.stash.core.data.smartmix.MixKind
import com.stash.core.data.smartmix.MixLeaning
import com.stash.core.data.smartmix.MixReason
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.SmartMix
import com.stash.core.data.smartmix.SmartMixWorker
import com.stash.core.data.social.LikeCoordinator
import com.stash.core.media.PlayerRepository
import com.stash.core.model.PlaybackSource
import com.stash.core.model.Track
import com.stash.feature.home.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One of a mix's songs, with why it is there; null when that isn't known. */
data class MixSong(val track: Track, val why: MixReason?)

/** Everything the page of a mix shows. */
data class MixSongsState(
    val mix: SmartMix,
    val songs: List<MixSong>,
    /** Songs its sources named and that can't play here. */
    val ideas: List<MixIdea>,
    /** Null for My Taste, which is all the listener's. */
    val leaning: MixLeaning?,
    val making: Boolean,
)

/** "Why these songs?": a mix's songs with their reasons, how far it goes, and what couldn't be in it. */
@HiltViewModel
class MixSongsViewModel internal constructor(
    playlistId: Long,
    repository: MixRepository,
    music: MusicRepository,
    private val leanings: MixLeaningPreference,
    private val likes: LikeCoordinator,
    private val player: PlayerRepository,
    private val remake: suspend (MixKey) -> Boolean,
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        saved: SavedStateHandle,
        repository: MixRepository,
        music: MusicRepository,
        leanings: MixLeaningPreference,
        likes: LikeCoordinator,
        player: PlayerRepository,
    ) : this(requireNotNull(saved["playlistId"]), repository, music, leanings, likes, player, { SmartMixWorker.renew(context, it) })

    private val making = MutableStateFlow(false)

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** A line for a toast, with the mix's name in it. */
    val messages: SharedFlow<Int> = _messages.asSharedFlow()

    /** Null until it is read, and once the mix is gone. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<MixSongsState?> = run {
        val mix = repository.observe().map { all -> all.firstOrNull { it.playlistId == playlistId } }
        val content = mix.filterNotNull().distinctUntilChangedBy { it.key }.flatMapLatest { m ->
            combine(music.getTracksByPlaylist(playlistId), repository.observeSongs(m.key), leaningOf(m.key.kind)) { tracks, said, leaning ->
                Triple(tracks.map { MixSong(it, said.reasons[it.id]) }, said.ideas, leaning)
            }
        }
        combine(mix, content, making) { m, (songs, ideas, leaning), busy -> m?.let { MixSongsState(it, songs, ideas, leaning, busy) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

    private fun leaningOf(kind: MixKind): Flow<MixLeaning?> =
        if (kind == MixKind.MY_TASTE) kotlinx.coroutines.flow.flowOf(null) else leanings.observe(kind)

    fun play(index: Int) {
        val now = state.value ?: return
        viewModelScope.launch {
            player.setQueue(now.songs.map { it.track }, startIndex = index, source = PlaybackSource.Playlist(now.mix.playlistId, now.mix.name))
        }
    }

    fun like(track: Track) {
        viewModelScope.launch { likes.setLiked(track.id, liked = track.stashLikedAt == null) }
    }

    /** Goes nearer or further from now on, and makes the mix again to show it. */
    fun lean(to: MixLeaning) {
        val now = state.value ?: return
        if (to == now.leaning || now.making) return
        viewModelScope.launch {
            leanings.set(now.mix.key.kind, to)
            makeAgain(now.mix.key)
        }
    }

    fun renew() {
        val now = state.value ?: return
        if (now.making) return
        viewModelScope.launch { makeAgain(now.mix.key) }
    }

    private suspend fun makeAgain(key: MixKey) {
        making.value = true
        try {
            @StringRes val said = if (remake(key)) R.string.home_smart_made else R.string.home_smart_not_made
            _messages.emit(said)
        } finally {
            making.value = false
        }
    }
}
