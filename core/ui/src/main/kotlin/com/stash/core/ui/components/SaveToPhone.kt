package com.stash.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhonelinkErase
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.stash.core.model.Track
import com.stash.core.model.isScannedSong
import com.stash.core.ui.R
import com.stash.core.ui.selection.SelectionAction
import kotlinx.coroutines.flow.Flow

/** What a "Save to phone" tap is about. */
sealed interface PhoneSaveTarget {
    /** One song, or a selection. */
    data class Songs(val songs: List<Track>) : PhoneSaveTarget

    /** An album of the library, by its row there: its songs. */
    data class Album(val playlistId: Long) : PhoneSaveTarget

    /** A playlist: its songs and its list, kept up to date from then on. */
    data class Playlist(val playlistId: Long) : PhoneSaveTarget
}

/**
 * "Save to phone" for the menus: a copy in the phone's `Music/Aincrad Music`, for any other player. The app says what
 * each tap did.
 */
@Stable
interface SaveToPhone {
    fun isSaved(target: PhoneSaveTarget): Flow<Boolean>

    /** Copies it, downloading first what isn't downloaded. */
    fun save(target: PhoneSaveTarget)

    /** Removes the copies only. */
    fun remove(target: PhoneSaveTarget)
}

/** Null where there is no saving to the phone (Android 9 and earlier, a preview): every entry hides then. */
val LocalSaveToPhone = staticCompositionLocalOf<SaveToPhone?> { null }

/**
 * True when [track] can be saved from its menu: not a file of this phone (All Songs), which any player sees already, and
 * downloaded or downloadable (a SoundCloud preview isn't).
 */
fun canSaveToPhone(track: Track): Boolean = !track.isScannedSong && (track.isDownloaded || !track.soundCloudPreview)

/**
 * The "Save to phone" row for a song's menu, or "Remove from phone" once its copy is there; nothing until that is known,
 * so a tap never lands on the other one. [onDismiss] closes the sheet first.
 */
@Composable
fun SaveToPhoneOption(track: Track, onDismiss: () -> Unit) {
    if (!canSaveToPhone(track)) return
    SaveToPhoneRow(PhoneSaveTarget.Songs(listOf(track)), onDismiss)
}

/**
 * [SaveToPhoneOption] for an album or a playlist too. Taking many songs off the phone at once asks for a second tap: their
 * files are gone after it.
 */
@Composable
fun SaveToPhoneRow(target: PhoneSaveTarget, onDismiss: () -> Unit) {
    val phone = LocalSaveToPhone.current ?: return
    val saved by produceState<Boolean?>(null, phone, target) { phone.isSaved(target).collect { value = it } }
    var asked by remember(target) { mutableStateOf(false) }
    when (saved) {
        null -> Unit
        false -> SheetOptionRow(
            icon = Icons.Default.PhoneAndroid,
            label = stringResource(R.string.save_to_phone),
            onClick = { onDismiss(); phone.save(target) },
        )
        true -> SheetOptionRow(
            icon = Icons.Default.PhonelinkErase,
            label = stringResource(if (asked) R.string.remove_from_phone_confirm else R.string.remove_from_phone),
            onClick = {
                if (target is PhoneSaveTarget.Songs || asked) {
                    onDismiss()
                    phone.remove(target)
                } else {
                    asked = true
                }
            },
        )
    }
}

/**
 * "Save to phone" for the bar of a multi-selection; null when these [songs] can't be saved, or this phone has no copies.
 * [onDone] ends the selection.
 */
@Composable
fun saveToPhoneAction(songs: List<Track>, onDone: () -> Unit): SelectionAction? {
    val phone = LocalSaveToPhone.current
    val label = stringResource(R.string.save_to_phone)
    val able = songs.filter(::canSaveToPhone)
    if (phone == null || able.isEmpty()) return null
    return SelectionAction("save_phone", label, Icons.Default.PhoneAndroid) {
        phone.save(PhoneSaveTarget.Songs(able))
        onDone()
    }
}
