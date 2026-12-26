package com.stash.core.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDownOffAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.stash.core.model.Track
import com.stash.core.ui.R

/** The listener telling the mixes and radios what to leave out. The app asks what about the song it is: itself, its artist, its genre. */
@Stable
fun interface MixFeedback {
    fun ask(track: Track)
}

/** Null where there are no mixes to tell (a preview, a test): the entry hides then. */
val LocalMixFeedback = staticCompositionLocalOf<MixFeedback?> { null }

/** "Less of this in mixes" for a song's menu. [onDismiss] closes the sheet first. */
@Composable
fun MixFeedbackOption(track: Track, onDismiss: () -> Unit) {
    val mixes = LocalMixFeedback.current ?: return
    SheetOptionRow(
        icon = Icons.Default.ThumbDownOffAlt,
        label = stringResource(R.string.mix_feedback),
        onClick = { onDismiss(); mixes.ask(track) },
    )
}
