package com.stash.core.ui.selection

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.stash.core.ui.R
import com.stash.core.ui.nervegear.NerveGearConfirmButton
import com.stash.core.ui.nervegear.NerveGearCancelButton
import com.stash.core.ui.text.scrollingText

/**
 * The one confirmation every multi-select list (Library Songs/Liked, album, artist, playlist and
 * Liked detail) shows before a batch "Remove download" (see [removeDownloadsNeedsConfirm]).
 * Shared so the copy, and the guard itself, can't drift between the five screens.
 *
 * @param count Songs whose downloads would be removed.
 * @param totalBytes Their combined file size; 0 when unknown (the size is then left out).
 */
@Composable
fun RemoveDownloadsConfirmDialog(
    count: Int,
    totalBytes: Long,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val resources = LocalContext.current.resources
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(removeDownloadsTitle(count).resolve(resources)) },
        text = scrollingText { Text(removeDownloadsBody(totalBytes).resolve(resources)) },
        confirmButton = {
            NerveGearConfirmButton(onClick = onConfirm, destructive = true) {
                Text(stringResource(R.string.remove_downloads_confirm))
            }
        },
        dismissButton = {
            NerveGearCancelButton(onClick = onDismiss) { Text(stringResource(R.string.ui_cancel)) }
        },
    )
}
