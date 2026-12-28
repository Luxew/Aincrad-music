package com.stash.feature.settings.phone

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stash.core.data.db.dao.PhoneCopyCount
import com.stash.core.data.db.dao.UnsavedPhoneDownloads
import com.stash.core.data.prefs.PhoneCopyFormat
import com.stash.core.ui.nervegear.NerveGearCancelButton
import com.stash.core.ui.nervegear.NerveGearConfirmButton
import com.stash.core.ui.text.scrollingText
import com.stash.data.download.phone.SaveToPhoneCoordinator
import com.stash.data.download.phone.SaveToPhoneState
import com.stash.feature.settings.R
import com.stash.feature.settings.components.SettingsChoice
import com.stash.feature.settings.components.SettingsChoiceSheet
import com.stash.feature.settings.components.SettingsGroupCard
import com.stash.feature.settings.components.SettingsKey
import com.stash.feature.settings.components.SettingsNavRow
import com.stash.feature.settings.components.SettingsRowPadH
import com.stash.feature.settings.components.SettingsRowPadV
import com.stash.feature.settings.components.SettingsSectionLabel
import com.stash.feature.settings.components.SettingsToggleRow
import com.stash.feature.settings.components.SettingsValueRow
import com.stash.feature.settings.components.settingsTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SaveToPhoneUiState(
    val saveNewDownloads: Boolean = false,
    val saved: PhoneCopyCount = PhoneCopyCount(0, 0),
    /** The listener's downloads that have no copy. */
    val unsaved: UnsavedPhoneDownloads = UnsavedPhoneDownloads(0, 0, 0),
    val failed: Int = 0,
    val work: SaveToPhoneState = SaveToPhoneState(),
    val format: PhoneCopyFormat = PhoneCopyFormat.ORIGINAL,
) {
    /** What copies of [unsaved] would take, in the format chosen now. */
    val unsavedBytes: Long get() = if (format == PhoneCopyFormat.MP3) unsaved.mp3Bytes else unsaved.bytes
}

/** Settings › Library & storage › Other players ([SaveToPhoneCoordinator]). */
@HiltViewModel
class SaveToPhoneSettingsViewModel @Inject constructor(
    private val coordinator: SaveToPhoneCoordinator,
) : ViewModel() {
    val available: Boolean get() = coordinator.available

    /** Null until it has been read once, so the switch never shows the other way for a moment. */
    val state: StateFlow<SaveToPhoneUiState?> = combine(
        coordinator.saveNewDownloads,
        coordinator.saved,
        coordinator.unsavedDownloads,
        coordinator.failed,
        coordinator.state,
    ) { new, saved, unsaved, failed, work -> SaveToPhoneUiState(new, saved, unsaved, failed, work) }
        .combine(coordinator.format) { state, format -> state.copy(format = format) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSaveNewDownloads(on: Boolean) = launch { coordinator.setSaveNewDownloads(on) }
    fun setFormat(format: PhoneCopyFormat) = launch { coordinator.setFormat(format) }
    fun saveExisting() = launch { coordinator.saveExisting() }
    fun retry() = launch { coordinator.retry() }
    fun cancel() = launch { coordinator.cancel() }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

/**
 * The "Other players" group: new downloads copied too, the copies' format, the downloads there already, and how the
 * copying goes. Nothing on Android 9 and earlier, where the Music folder takes a permission the app doesn't ask for.
 */
@Composable
internal fun SaveToPhoneSection(viewModel: SaveToPhoneSettingsViewModel = hiltViewModel()) {
    if (!viewModel.available) return
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val context = LocalContext.current
    val size = { bytes: Long -> Formatter.formatShortFileSize(context, bytes) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var choosingFormat by rememberSaveable { mutableStateOf(false) }

    SettingsSectionLabel(stringResource(R.string.settings_phone_section))
    SettingsGroupCard(
        rows = listOfNotNull<@Composable () -> Unit>(
            {
                SettingsToggleRow(
                    title = stringResource(R.string.settings_phone_new_title),
                    subtitle = stringResource(R.string.settings_phone_new_subtitle),
                    checked = state.saveNewDownloads,
                    onCheckedChange = viewModel::setSaveNewDownloads,
                    modifier = Modifier.settingsTarget(SettingsKey.SAVE_TO_PHONE),
                )
            },
            {
                SettingsValueRow(
                    title = stringResource(R.string.settings_phone_format_title),
                    value = stringResource(state.format.label()),
                    onClick = { choosingFormat = true },
                    modifier = Modifier.settingsTarget(SettingsKey.SAVE_TO_PHONE_FORMAT),
                )
            },
            if (state.unsaved.songs > 0 && !state.work.running) {
                {
                    SettingsNavRow(
                        title = pluralStringResource(R.plurals.settings_phone_existing_title, state.unsaved.songs, state.unsaved.songs),
                        subtitle = stringResource(R.string.settings_phone_existing_subtitle, size(state.unsavedBytes)),
                        onClick = { asking = true },
                    )
                }
            } else {
                null
            },
            { SaveToPhoneStatus(state, size, onCancel = viewModel::cancel, onRetry = viewModel::retry) },
        ),
    )

    if (choosingFormat) {
        SettingsChoiceSheet(
            title = stringResource(R.string.settings_phone_format_title),
            choices = listOf(
                SettingsChoice(PhoneCopyFormat.ORIGINAL, stringResource(PhoneCopyFormat.ORIGINAL.label()), stringResource(R.string.settings_phone_format_original_desc)),
                SettingsChoice(PhoneCopyFormat.MP3, stringResource(PhoneCopyFormat.MP3.label()), stringResource(R.string.settings_phone_format_mp3_desc)),
            ),
            selected = state.format,
            onSelect = viewModel::setFormat,
            onDismiss = { choosingFormat = false },
            footer = stringResource(R.string.settings_phone_format_note),
        )
    }

    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            title = {
                Text(
                    text = pluralStringResource(R.plurals.settings_phone_existing_title, state.unsaved.songs, state.unsaved.songs),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = scrollingText {
                Text(
                    text = stringResource(R.string.settings_phone_existing_dialog, size(state.unsavedBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                NerveGearConfirmButton(onClick = { asking = false; viewModel.saveExisting() }) {
                    Text(stringResource(R.string.settings_phone_existing_confirm))
                }
            },
            dismissButton = {
                NerveGearCancelButton(onClick = { asking = false }) { Text(stringResource(R.string.settings_cancel)) }
            },
        )
    }
}

private fun PhoneCopyFormat.label(): Int = when (this) {
    PhoneCopyFormat.ORIGINAL -> R.string.settings_phone_format_original
    PhoneCopyFormat.MP3 -> R.string.settings_phone_format_mp3
}

/** What is on the phone, or how the copying goes, with the one button that applies. */
@Composable
private fun SaveToPhoneStatus(state: SaveToPhoneUiState, size: (Long) -> String, onCancel: () -> Unit, onRetry: () -> Unit) {
    val work = state.work
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsRowPadH, vertical = SettingsRowPadV)) {
        Text(
            text = if (state.saved.songs > 0) {
                pluralStringResource(R.plurals.settings_phone_saved, state.saved.songs, state.saved.songs, size(state.saved.bytes))
            } else {
                stringResource(R.string.settings_phone_none)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (work.running && work.total > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_phone_running, (work.done + 1).coerceAtMost(work.total), work.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { work.done.toFloat() / work.total },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
            )
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_cancel)) }
            return@Column
        }
        val problem = when {
            work.missingBytes != null -> stringResource(R.string.settings_phone_no_room, size(work.missingBytes!!))
            state.failed > 0 -> pluralStringResource(R.plurals.settings_phone_failed, state.failed, state.failed)
            else -> null
        }
        if (problem != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_phone_retry)) }
        }
    }
}
