package com.stash.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhonelinkErase
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.stash.core.model.Track
import com.stash.core.model.isScannedSong
import com.stash.core.ui.R
import kotlinx.coroutines.flow.Flow

/** What a "Save to phone" tap is about. */
sealed interface PhoneSaveTarget {
    /** One song, or a selection. */
    data class Songs(val songs: List<Track>) : PhoneSaveTarget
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

@Composable
fun SaveToPhoneRow(target: PhoneSaveTarget, onDismiss: () -> Unit) {
    val phone = LocalSaveToPhone.current ?: return
    val saved by produceState<Boolean?>(null, phone, target) { phone.isSaved(target).collect { value = it } }
    when (saved) {
        null -> Unit
        false -> SheetOptionRow(
            icon = Icons.Default.PhoneAndroid,
            label = stringResource(R.string.save_to_phone),
            onClick = { onDismiss(); phone.save(target) },
        )
        true -> SheetOptionRow(
            icon = Icons.Default.PhonelinkErase,
            label = stringResource(R.string.remove_from_phone),
            onClick = { onDismiss(); phone.remove(target) },
        )
    }
}
