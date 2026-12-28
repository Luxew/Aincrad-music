package com.stash.feature.settings.phone

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stash.core.model.Track
import com.stash.core.ui.components.LocalSaveToPhone
import com.stash.core.ui.components.PhoneSaveTarget
import com.stash.core.ui.components.SaveToPhone
import com.stash.core.ui.nervegear.NerveGearCancelButton
import com.stash.core.ui.nervegear.NerveGearConfirmButton
import com.stash.core.ui.text.scrollingText
import com.stash.data.download.phone.SaveToPhoneCoordinator
import com.stash.data.download.phone.SaveToPhoneResult
import com.stash.feature.settings.R
import com.stash.feature.settings.cloud.rememberCloudMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What a tap did, for the message that says so. */
sealed interface PhoneMessage {
    data class Saving(val result: SaveToPhoneResult, val playlist: Boolean = false) : PhoneMessage
    data object Removed : PhoneMessage

    /** An album, a playlist or a selection. */
    data object RemovedMany : PhoneMessage
    data object SaveFailed : PhoneMessage
    data object RemoveFailed : PhoneMessage
}

/** A [PhoneMessage] in words: "Saving to Music/Aincrad Music." */
internal fun PhoneMessage.text(context: Context): String {
    val resources = context.resources
    fun songs(id: Int, count: Int) = resources.getQuantityString(id, count, count).takeIf { count > 0 }
    return when (this) {
        is PhoneMessage.Saving -> listOfNotNull(
            songs(R.plurals.settings_phone_message_saving, result.copying),
            songs(R.plurals.settings_phone_message_downloading, result.downloading),
            songs(R.plurals.settings_phone_message_refused, result.refused),
            if (playlist && result.refused == 0) resources.getString(R.string.settings_phone_message_playlist) else null,
        ).joinToString(" ")
        PhoneMessage.Removed -> resources.getString(R.string.settings_phone_message_removed)
        PhoneMessage.RemovedMany -> resources.getString(R.string.settings_phone_message_removed_many)
        PhoneMessage.SaveFailed -> resources.getString(R.string.settings_phone_message_save_failed)
        PhoneMessage.RemoveFailed -> resources.getString(R.string.settings_phone_message_remove_failed)
    }
}

/** Behind every "Save to phone" menu entry: whether the copy is there, the tap itself, and what it did. */
@HiltViewModel
class SaveToPhoneHostViewModel @Inject constructor(
    private val coordinator: SaveToPhoneCoordinator,
) : ViewModel(), SaveToPhone {

    val available: Boolean get() = coordinator.available

    private val _messages = MutableSharedFlow<PhoneMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<PhoneMessage> = _messages.asSharedFlow()

    override fun isSaved(target: PhoneSaveTarget): Flow<Boolean> = when (target) {
        is PhoneSaveTarget.Songs -> target.songs.singleOrNull()?.libraryId()?.let(coordinator::isSaved) ?: flowOf(false)
        is PhoneSaveTarget.Album -> coordinator.isAlbumSaved(target.playlistId)
        is PhoneSaveTarget.Playlist -> coordinator.isPlaylistSaved(target.playlistId)
    }

    /** A selection with many songs to download, waiting for the listener to say yes; null when there is none. */
    private val _toConfirm = MutableStateFlow<PhoneSaveTarget.Songs?>(null)
    val toConfirm: StateFlow<PhoneSaveTarget.Songs?> = _toConfirm.asStateFlow()

    override fun save(target: PhoneSaveTarget) {
        if (target is PhoneSaveTarget.Songs && target.toDownload() > CONFIRM_ABOVE) _toConfirm.value = target else saveNow(target)
    }

    fun answer(yes: Boolean) {
        val target = _toConfirm.value ?: return
        _toConfirm.value = null
        if (yes) saveNow(target)
    }

    private fun saveNow(target: PhoneSaveTarget) = act(PhoneMessage.SaveFailed) {
        when (target) {
            is PhoneSaveTarget.Songs -> PhoneMessage.Saving(coordinator.save(target.songs))
            is PhoneSaveTarget.Album -> PhoneMessage.Saving(coordinator.saveAlbum(target.playlistId))
            is PhoneSaveTarget.Playlist -> PhoneMessage.Saving(coordinator.savePlaylist(target.playlistId), playlist = true)
        }
    }

    override fun remove(target: PhoneSaveTarget) = act(PhoneMessage.RemoveFailed) {
        when (target) {
            is PhoneSaveTarget.Songs -> coordinator.remove(target.songs.mapNotNull { it.libraryId() })
            is PhoneSaveTarget.Album -> coordinator.removeAlbum(target.playlistId)
            is PhoneSaveTarget.Playlist -> coordinator.removePlaylist(target.playlistId)
        }
        if (target is PhoneSaveTarget.Songs && target.songs.size == 1) PhoneMessage.Removed else PhoneMessage.RemovedMany
    }

    private fun act(failed: PhoneMessage, block: suspend () -> PhoneMessage) {
        viewModelScope.launch {
            val message = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("SaveToPhone", "the tap failed: ${e.javaClass.simpleName}")
                failed
            }
            _messages.tryEmit(message)
        }
    }

    /**
     * The song's library row, or null for one that only streams: its id is made from its video's and can be, by chance,
     * another song's row.
     */
    private fun Track.libraryId(): Long? =
        id.takeIf { it > 0 && (youtubeId.isNullOrBlank() || it != youtubeId.hashCode().toLong()) }

    companion object {
        /** As the Library's own Download on a selection: up to here it doesn't ask. */
        const val CONFIRM_ABOVE = 100
    }
}

private fun PhoneSaveTarget.Songs.toDownload(): Int = songs.count { !it.isDownloaded }

/** Provides [LocalSaveToPhone] to [content] on the phones that can have copies, and says what each tap did. */
@Composable
fun SaveToPhoneHost(
    viewModel: SaveToPhoneHostViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val show = rememberCloudMessages()
    LaunchedEffect(viewModel, show) {
        viewModel.messages.collect { message -> message.text(context).takeIf { it.isNotEmpty() }?.let(show) }
    }
    CompositionLocalProvider(LocalSaveToPhone provides viewModel.takeIf { it.available }) { content() }

    val toConfirm by viewModel.toConfirm.collectAsStateWithLifecycle()
    toConfirm?.let { selection ->
        val songs = selection.toDownload()
        AlertDialog(
            onDismissRequest = { viewModel.answer(false) },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            title = { Text(pluralStringResource(R.plurals.settings_phone_many_title, songs, songs), style = MaterialTheme.typography.titleLarge) },
            text = scrollingText {
                Text(
                    text = stringResource(R.string.settings_phone_many_dialog),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                NerveGearConfirmButton(onClick = { viewModel.answer(true) }) { Text(stringResource(R.string.settings_phone_existing_confirm)) }
            },
            dismissButton = {
                NerveGearCancelButton(onClick = { viewModel.answer(false) }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}
