package com.stash.feature.home.mixes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.MixTaste
import com.stash.feature.home.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the listener asked of the mixes, to look over and take back. */
@HiltViewModel
class MixTastesViewModel @Inject constructor(private val repository: MixRepository) : ViewModel() {
    /** Null until it is read. */
    val tastes: StateFlow<List<MixTaste>?> = repository.tastes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun takeBack(taste: MixTaste) {
        viewModelScope.launch { repository.unsay(taste) }
    }
}

/** "What you don't want in mixes": the songs, artists and genres said no to, each with a way back. */
@Composable
fun MixTastesScreen(onBack: () -> Unit, viewModel: MixTastesViewModel = hiltViewModel()) {
    val tastes by viewModel.tastes.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize()) {
        item { PageHeader(stringResource(R.string.home_tastes_title), onBack) }
        item {
            Text(
                stringResource(if (tastes?.isEmpty() == true) R.string.home_tastes_none else R.string.home_tastes_about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        items(tastes.orEmpty(), key = { it.toString() }) { taste -> TasteRow(taste) { viewModel.takeBack(taste) } }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun TasteRow(taste: MixTaste, onTakeBack: () -> Unit) {
    val (name, what) = when (taste) {
        is MixTaste.NotSong -> taste.title to stringResource(R.string.home_tastes_not_song, taste.artist)
        is MixTaste.NotArtist -> taste.name to stringResource(R.string.home_tastes_not_artist)
        is MixTaste.LessArtist -> taste.name to stringResource(R.string.home_tastes_less_artist)
        is MixTaste.LessGenre -> GenreNormalizer.displayName(taste.genre) to stringResource(R.string.home_tastes_less_genre)
    }
    val spoken = stringResource(R.string.home_tastes_take_back_spoken, name)
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onTakeBack, modifier = Modifier.semantics { contentDescription = spoken }) { Text(stringResource(R.string.home_tastes_take_back)) }
    }
}
