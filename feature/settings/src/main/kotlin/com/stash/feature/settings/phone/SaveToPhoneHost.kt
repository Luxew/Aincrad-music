package com.stash.feature.settings.phone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stash.core.model.Track
import com.stash.core.ui.components.LocalSaveToPhone
import com.stash.core.ui.components.PhoneSaveTarget
import com.stash.core.ui.components.SaveToPhone
import com.stash.data.download.phone.SaveToPhoneCoordinator
import com.stash.data.download.phone.SaveToPhoneResult
import com.stash.feature.settings.R
import com.stash.feature.settings.cloud.rememberCloudMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What a tap did, for the message that says so. */
sealed interface PhoneMessage {
    data class Saving(val result: SaveToPhoneResult) : PhoneMessage
    data object Removed : PhoneMessage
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
        ).joinToString(" ")
        PhoneMessage.Removed -> resources.getString(R.string.settings_phone_message_removed)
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
    }

    override fun save(target: PhoneSaveTarget) = act(PhoneMessage.SaveFailed) {
        when (target) {
            is PhoneSaveTarget.Songs -> PhoneMessage.Saving(coordinator.save(target.songs))
        }
    }

    override fun remove(target: PhoneSaveTarget) = act(PhoneMessage.RemoveFailed) {
        when (target) {
            is PhoneSaveTarget.Songs -> coordinator.remove(target.songs.mapNotNull { it.libraryId() })
        }
        PhoneMessage.Removed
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
}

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
}
