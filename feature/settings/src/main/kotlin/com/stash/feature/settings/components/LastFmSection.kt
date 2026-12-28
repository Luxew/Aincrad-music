package com.stash.feature.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.stash.core.data.lastfm.LastFmKeyOrigin
import com.stash.core.data.lastfm.LastFmKeySave
import com.stash.core.ui.nervegear.NerveGearCancelButton
import com.stash.core.ui.nervegear.NerveGearConfirmButton
import com.stash.core.ui.text.scrollingText
import com.stash.feature.settings.LastFmAuthState
import com.stash.feature.settings.LastFmKeyUiState
import com.stash.feature.settings.R
import com.stash.core.ui.R as UiR

/** Last.fm's brand red. */
private val LastFmRed = Color(0xFFD51007)

/**
 * Last.fm on Accounts & Sync, in the same card as every other account. Its
 * sign-in is a browser round-trip, so the card has one state the others don't:
 * waiting for the listener to approve Stash on last.fm, where Finish leads.
 *
 * Without a Last.fm API key the card asks for the listener's own (Add key): the
 * public build carries none. The key row says whose key is in force and changes
 * or removes the listener's ([keyState], kept sealed with Android Keystore).
 * Once connected, the card carries Last.fm's own settings: first-artist-only
 * scrobbles, the queue, and what Last.fm did with the listens (loving hearted
 * songs only where [loveOffered], never in Aincrad Music).
 *
 * Pure presentation; the caller owns all state.
 */
@Composable
fun LastFmAccountCard(
    state: LastFmAuthState,
    onConnect: () -> Unit,
    onFinish: () -> Unit,
    onDisconnect: () -> Unit,
    onCancel: () -> Unit,
    onSyncScrobblesNow: () -> Unit,
    isScrobbleDraining: Boolean,
    drainMessage: String?,
    firstArtistOnly: Boolean,
    onFirstArtistOnlyChange: (Boolean) -> Unit,
    loveEnabled: Boolean,
    onLoveToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    loveStatus: com.stash.core.data.social.LikeMirrorStatus? = null,
    onLoveRetry: () -> Unit = {},
    /** Whether the "love hearted songs" row shows: [com.stash.core.data.lastfm.LastFmMethodPolicy.lovesAllowed]. */
    loveOffered: Boolean = com.stash.core.data.lastfm.LastFmMethodPolicy.lovesAllowed,
    /** The API key in force and the listens' tally ([com.stash.feature.settings.LastFmKeyViewModel]). */
    keyState: LastFmKeyUiState = LastFmKeyUiState(),
    onSaveKey: (apiKey: String, apiSecret: String) -> Unit = { _, _ -> },
    onRemoveKey: () -> Unit = {},
    onKeyDialogClosed: () -> Unit = {},
) {
    var showKeyDialog by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    // A key saved closes the dialog.
    LaunchedEffect(keyState.saves) { showKeyDialog = false }
    if (showKeyDialog) {
        LastFmKeyDialog(
            saving = keyState.saving,
            error = keyState.error,
            onSave = onSaveKey,
            onDismiss = {
                showKeyDialog = false
                onKeyDialogClosed()
            },
        )
    }
    if (confirmRemove) {
        LastFmRemoveKeyDialog(
            onConfirm = {
                confirmRemove = false
                onRemoveKey()
            },
            onDismiss = { confirmRemove = false },
        )
    }

    if (state == LastFmAuthState.NotConfigured) {
        AccountCard(
            serviceName = "Last.fm",
            icon = ImageVector.vectorResource(UiR.drawable.ic_brand_lastfm),
            accentColor = LastFmRed,
            statusText = stringResource(R.string.settings_lastfm_key_needed),
            statusTone = AccountStatusTone.NEUTRAL,
            modifier = modifier,
        ) {
            AccountConnectButton(
                LastFmRed,
                onClick = { showKeyDialog = true },
                label = stringResource(R.string.settings_lastfm_key_add),
            )
        }
        return
    }
    val showKeyRow = state !is LastFmAuthState.AwaitingAuth && keyState.origin != LastFmKeyOrigin.NONE
    val (statusText, tone) = when (state) {
        is LastFmAuthState.Connected ->
            stringResource(R.string.settings_lastfm_connected_as, state.username) to AccountStatusTone.CONNECTED
        is LastFmAuthState.AwaitingAuth ->
            stringResource(R.string.settings_lastfm_waiting_approval_body) to AccountStatusTone.NEUTRAL
        is LastFmAuthState.Error -> state.message to AccountStatusTone.ERROR
        else -> stringResource(R.string.settings_account_not_connected) to AccountStatusTone.NEUTRAL
    }
    AccountCard(
        serviceName = "Last.fm",
        icon = ImageVector.vectorResource(UiR.drawable.ic_brand_lastfm),
        accentColor = LastFmRed,
        statusText = statusText,
        statusTone = tone,
        modifier = modifier,
        // While the browser approval is pending, the key it was asked with stays put.
        extraContent = if (!showKeyRow && state !is LastFmAuthState.Connected) null else ({
            if (showKeyRow) {
                LastFmKeyRow(
                    origin = keyState.origin,
                    onChange = { showKeyDialog = true },
                    onRemove = { confirmRemove = true },
                )
            }
            if (state is LastFmAuthState.Connected) {
                val connected: LastFmAuthState.Connected = state
                // Aincrad Music's Last.fm only scrobbles: hearts are no Last.fm loves (LastFmMethodPolicy).
                if (loveOffered) {
                    LikeMirrorToggleRow(
                        title = stringResource(R.string.settings_like_mirror_lastfm_title),
                        checked = loveEnabled,
                        onToggle = onLoveToggle,
                        status = loveStatus,
                        onRetry = onLoveRetry,
                    )
                }
                SettingsToggleRow(
                    title = stringResource(R.string.settings_lastfm_first_artist_only_title),
                    subtitle = stringResource(R.string.settings_lastfm_first_artist_only_desc),
                    checked = firstArtistOnly,
                    onCheckedChange = onFirstArtistOnlyChange,
                )
                ScrobbleQueueRow(
                    pending = connected.pendingScrobbles,
                    draining = isScrobbleDraining,
                    message = drainMessage,
                    onSendNow = onSyncScrobblesNow,
                )
                LastFmTallyRow(sent = keyState.sent, rejected = keyState.rejected)
            }
        }),
    ) {
        when (state) {
            is LastFmAuthState.Connected -> AccountDisconnectButton(onDisconnect)
            is LastFmAuthState.AwaitingAuth -> Column(horizontalAlignment = Alignment.End) {
                AccountConnectButton(
                    LastFmRed,
                    onFinish,
                    label = stringResource(R.string.settings_lastfm_finish_connecting),
                )
                TextButton(onClick = onCancel) { Text(stringResource(R.string.settings_cancel)) }
            }
            else -> AccountConnectButton(LastFmRed, onConnect)
        }
    }
}

/** Whose Last.fm key is in force, with Change (or Use mine) and, for the listener's own, Remove. */
@Composable
private fun LastFmKeyRow(origin: LastFmKeyOrigin, onChange: () -> Unit, onRemove: () -> Unit) {
    val own = origin == LastFmKeyOrigin.OWN
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SettingsRowPadH, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(if (own) R.string.settings_lastfm_key_own else R.string.settings_lastfm_key_build),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onChange) {
            Text(stringResource(if (own) R.string.settings_lastfm_key_change else R.string.settings_lastfm_key_use_own))
        }
        if (own) {
            TextButton(onClick = onRemove) { Text(stringResource(R.string.settings_lastfm_key_remove)) }
        }
    }
}

/** What Last.fm did with the listens sent so far: recorded, and not accepted. Nothing before the first. */
@Composable
private fun LastFmTallyRow(sent: Int, rejected: Int) {
    if (sent == 0 && rejected == 0) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsRowPadH, vertical = 4.dp),
    ) {
        if (sent > 0) {
            Text(
                text = pluralStringResource(R.plurals.settings_lastfm_tally_sent, sent, sent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (rejected > 0) {
            Text(
                text = pluralStringResource(R.plurals.settings_lastfm_tally_rejected, rejected, rejected),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The listener's own API key and shared secret. Held in [remember], not [androidx.compose.runtime.saveable.rememberSaveable]:
 * the secret must not go into the saved instance state. Both fields ask the keyboard not to learn what is typed.
 */
@Composable
private fun LastFmKeyDialog(
    saving: Boolean,
    error: LastFmKeySave?,
    onSave: (apiKey: String, apiSecret: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var apiKey by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }
    val canSave = apiKey.isNotBlank() && apiSecret.isNotBlank() && !saving
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text(stringResource(R.string.settings_lastfm_key_dialog_title)) },
        text = scrollingText {
            Column {
                Text(
                    text = stringResource(R.string.settings_lastfm_key_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.settings_lastfm_key_field)) },
                    singleLine = true,
                    enabled = !saving,
                    isError = error == LastFmKeySave.INVALID,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiSecret,
                    onValueChange = { apiSecret = it },
                    label = { Text(stringResource(R.string.settings_lastfm_secret_field)) },
                    singleLine = true,
                    enabled = !saving,
                    isError = error != null,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = error?.let { e ->
                        {
                            Text(
                                stringResource(
                                    if (e == LastFmKeySave.INVALID) R.string.settings_lastfm_key_invalid else R.string.settings_lastfm_key_failed,
                                ),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(apiKey, apiSecret) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            NerveGearConfirmButton(onClick = { onSave(apiKey, apiSecret) }, enabled = canSave) {
                Text(stringResource(if (saving) R.string.settings_lastfm_key_saving else R.string.settings_lastfm_key_save))
            }
        },
        dismissButton = {
            NerveGearCancelButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
private fun LastFmRemoveKeyDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text(stringResource(R.string.settings_lastfm_key_remove_title)) },
        text = scrollingText {
            Text(
                text = stringResource(R.string.settings_lastfm_key_remove_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            NerveGearConfirmButton(onClick = onConfirm, destructive = true) { Text(stringResource(R.string.settings_lastfm_key_remove)) }
        },
        dismissButton = {
            NerveGearCancelButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

/**
 * What's waiting to go to a scrobbling service, with Send now. Says nothing
 * when the queue is empty and nothing just happened: an empty queue is the
 * normal state and needs no row of its own.
 */
@Composable
internal fun ScrobbleQueueRow(
    pending: Int,
    draining: Boolean,
    message: String?,
    onSendNow: () -> Unit,
) {
    if (pending == 0 && message == null && !draining) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SettingsRowPadH, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A result message in weight as well as colour (the idle accent is near-white).
        Text(
            text = message ?: pluralStringResource(R.plurals.settings_scrobbles_waiting, pending, pending),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (message != null) androidx.compose.ui.text.font.FontWeight.Medium else null,
            color = if (message != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (draining) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.padding(12.dp).size(20.dp),
            )
        } else if (pending > 0) {
            TextButton(onClick = onSendNow) { Text(stringResource(R.string.settings_scrobbles_send_now)) }
        }
    }
}
