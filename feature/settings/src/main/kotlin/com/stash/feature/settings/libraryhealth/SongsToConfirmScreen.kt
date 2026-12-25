package com.stash.feature.settings.libraryhealth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.data.identity.IdentityDoubt
import com.stash.core.data.identity.SongDoubt
import com.stash.core.ui.components.GlassCard
import com.stash.core.ui.components.SectionHeader
import com.stash.core.ui.util.formatDuration
import com.stash.feature.settings.R

/** Library Health → Songs to confirm ([SongsToConfirmViewModel]): each song with the recordings it might be. */
@Composable
fun SongsToConfirmScreen(onNavigateBack: () -> Unit, viewModel: SongsToConfirmViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item { Header(onNavigateBack) }
        item {
            Text(
                text = stringResource(R.string.settings_identity_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        when {
            state.loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.songs.isEmpty() -> item {
                GlassCard {
                    Text(
                        text = stringResource(R.string.settings_identity_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                    )
                }
            }
            else -> items(state.songs, key = { it.song.id }) { song ->
                SongCard(
                    item = song,
                    onChoose = { viewModel.confirm(song.song.id, it) },
                    onNone = { viewModel.noneOfThese(song.song.id) },
                )
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun SongCard(item: SongDoubt, onChoose: (String) -> Unit, onNone: () -> Unit) {
    val song = item.song
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = details(song.artist, song.album, song.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            item.doubts.forEach { doubt ->
                Spacer(Modifier.height(12.dp))
                DoubtRow(doubt, onChoose = { onChoose(doubt.recordingId) })
            }
            TextButton(onClick = onNone, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.settings_identity_none_of_these))
            }
        }
    }
}

/** One recording it might be: who it is by, in MusicBrainz's words, then what tells it from the others. */
@Composable
private fun DoubtRow(doubt: IdentityDoubt, onChoose: () -> Unit) {
    val who = listOf(doubt.artist, doubt.artistNote).filter { it.isNotBlank() }.joinToString(SEPARATOR)
    val what = details(listOf(doubt.title, doubt.note).filter { it.isNotBlank() }.joinToString(SEPARATOR), doubt.album.orEmpty(), doubt.lengthMs ?: 0L)
    val spoken = stringResource(R.string.settings_identity_this_spoken, who, what)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(who, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.size(8.dp))
        // Every row's button reads the same on screen: out loud it says which recording it is.
        TextButton(onClick = onChoose, modifier = Modifier.semantics { contentDescription = spoken }) {
            Text(stringResource(R.string.settings_identity_this))
        }
    }
}

private fun details(first: String, album: String, durationMs: Long): String =
    listOfNotNull(first, album, durationMs.takeIf { it > 0 }?.let(::formatDuration)).filter { it.isNotBlank() }.joinToString(SEPARATOR)

@Composable
private fun Header(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.settings_back),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.size(4.dp))
        Text(
            text = stringResource(R.string.settings_identity_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Library Health's own card: how many songs wait, and the way to them. Nothing while there are none. */
@Composable
internal fun SongsToConfirmSection(state: SongsToConfirmState, onReview: () -> Unit) {
    val count = state.songs.size
    if (count == 0) return
    SectionHeader(title = stringResource(R.string.settings_identity_title))
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = pluralStringResource(R.plurals.settings_identity_count, count, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onReview) { Text(stringResource(R.string.settings_duplicates_review)) }
        }
    }
    Spacer(Modifier.height(20.dp))
}

private const val SEPARATOR = " · "
