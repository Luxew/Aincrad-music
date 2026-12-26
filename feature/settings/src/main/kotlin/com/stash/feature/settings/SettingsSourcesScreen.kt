package com.stash.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stash.core.data.prefs.SourcesPreference
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceChoice
import com.stash.feature.settings.components.SettingsGroupCard
import com.stash.feature.settings.components.SettingsScaffold
import com.stash.feature.settings.components.SettingsToggleRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SourcesViewModel @Inject constructor(private val preference: SourcesPreference) : ViewModel() {
    /** Null until it is read: a switch is never drawn on and then off. */
    val choice: StateFlow<SourceChoice?> = preference.choice.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun set(source: OutsideSource, on: Boolean) {
        viewModelScope.launch { preference.set(source, on) }
    }

    fun setLocalOnly(on: Boolean) {
        viewModelScope.launch { preference.setLocalOnly(on) }
    }
}

/** What each source is asked for. */
@StringRes
private fun OutsideSource.about(): Int = when (this) {
    OutsideSource.YOUTUBE_MUSIC -> R.string.settings_sources_youtube
    OutsideSource.LISTENBRAINZ -> R.string.settings_sources_listenbrainz
    OutsideSource.MUSICBRAINZ -> R.string.settings_sources_musicbrainz
    OutsideSource.COVER_ART_ARCHIVE -> R.string.settings_sources_covers
    OutsideSource.WIKIPEDIA -> R.string.settings_sources_wikipedia
}

/** The sources' own names: never translated. */
private fun OutsideSource.brand(): String = when (this) {
    OutsideSource.YOUTUBE_MUSIC -> "YouTube Music"
    OutsideSource.LISTENBRAINZ -> "ListenBrainz"
    OutsideSource.MUSICBRAINZ -> "MusicBrainz"
    OutsideSource.COVER_ART_ARCHIVE -> "Cover Art Archive"
    OutsideSource.WIKIPEDIA -> "Wikipedia"
}

/**
 * Settings › Accounts & Sync › Music information: "Local only" and a switch for each source the app asks for ideas and
 * for what songs and artists are. Playing, downloading and syncing are not here.
 */
@Composable
fun SettingsSourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SourcesViewModel = hiltViewModel()) {
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    SettingsScaffold(title = stringResource(R.string.settings_sources_title), onBack = onBack, modifier = modifier) {
        About(R.string.settings_sources_about)
        choice?.let { chosen ->
            SettingsGroupCard(
                rows = listOf<@Composable () -> Unit>({
                    SettingsToggleRow(
                        title = stringResource(R.string.settings_sources_local_only),
                        subtitle = stringResource(R.string.settings_sources_local_only_about),
                        checked = chosen.localOnly,
                        onCheckedChange = viewModel::setLocalOnly,
                    )
                }),
            )
            SettingsGroupCard(
                rows = OutsideSource.entries.map { source ->
                    @Composable {
                        SettingsToggleRow(
                            title = source.brand(),
                            subtitle = stringResource(source.about()),
                            checked = chosen.on(source),
                            enabled = !chosen.localOnly,
                            onCheckedChange = { viewModel.set(source, it) },
                        )
                    }
                },
            )
        }
        About(R.string.settings_sources_not_here)
    }
}

@Composable
private fun About(@StringRes text: Int) = Text(
    text = stringResource(text),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
)
