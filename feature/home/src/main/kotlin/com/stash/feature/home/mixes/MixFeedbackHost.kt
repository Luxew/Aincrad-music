package com.stash.feature.home.mixes

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.stash.core.common.primaryArtist
import com.stash.core.data.genre.ArtistGenreRepository
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.smartmix.MixRepository
import com.stash.core.data.smartmix.MixTaste
import com.stash.core.model.Track
import com.stash.core.ui.components.LocalMixFeedback
import com.stash.core.ui.components.MixFeedback
import com.stash.core.ui.text.scrollsIfTall
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.home.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Behind every "Less of this in mixes": what about the song it is, and keeping the answer. */
@HiltViewModel
class MixFeedbackViewModel @Inject constructor(
    private val repository: MixRepository,
    private val genres: ArtistGenreRepository,
) : ViewModel(), MixFeedback {

    /** The song asked about. [genre]: its artist's main one, once it is read and when there is one. */
    data class Question(val title: String, val artist: String, val credit: String, val genre: String? = null)

    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> = _question.asStateFlow()

    private val _kept = MutableSharedFlow<MixTaste>(extraBufferCapacity = 4)

    /** What was just kept, to say so. */
    val kept: SharedFlow<MixTaste> = _kept.asSharedFlow()

    override fun ask(track: Track) {
        val asked = Question(track.title, track.artist.primaryArtist(), track.artist)
        _question.value = asked
        viewModelScope.launch {
            val main = genres.genreIndex.first().genresFor(asked.artist)?.maxByOrNull { it.weight }?.genre ?: return@launch
            _question.update { if (it == asked) it.copy(genre = main) else it }
        }
    }

    fun dismiss() {
        _question.value = null
    }

    fun keep(taste: MixTaste) {
        _question.value = null
        viewModelScope.launch {
            repository.say(taste)
            _kept.emit(taste)
        }
    }
}

/** Provides [LocalMixFeedback] to [content], asks what each tap is about and says what it did. */
@Composable
fun MixFeedbackHost(viewModel: MixFeedbackViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.kept.collect { Toast.makeText(context, it.keptText(context), Toast.LENGTH_LONG).show() }
    }
    CompositionLocalProvider(LocalMixFeedback provides viewModel) { content() }
    val question by viewModel.question.collectAsStateWithLifecycle()
    question?.let { MixFeedbackSheet(it, onKeep = viewModel::keep, onDismiss = viewModel::dismiss) }
}

internal fun MixTaste.keptText(context: Context): String = when (this) {
    is MixTaste.NotSong -> context.getString(R.string.home_taste_kept_not_song, title)
    is MixTaste.NotArtist -> context.getString(R.string.home_taste_kept_not_artist, name)
    is MixTaste.LessArtist -> context.getString(R.string.home_taste_kept_less, name)
    is MixTaste.LessGenre -> context.getString(R.string.home_taste_kept_less, GenreNormalizer.displayName(genre))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MixFeedbackSheet(question: MixFeedbackViewModel.Question, onKeep: (MixTaste) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.scrollsIfTall()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.home_taste_ask), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.home_taste_ask_about),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = StashTheme.extendedColors.glassBorderBright)
            SheetRow(Icons.Default.MusicOff, stringResource(R.string.home_taste_not_song, question.title)) {
                onKeep(MixTaste.NotSong(question.title, question.credit))
            }
            SheetRow(Icons.Default.PersonRemove, stringResource(R.string.home_taste_less, question.artist)) { onKeep(MixTaste.LessArtist(question.artist)) }
            SheetRow(Icons.Default.PersonOff, stringResource(R.string.home_taste_not_artist, question.artist)) { onKeep(MixTaste.NotArtist(question.artist)) }
            question.genre?.let { genre ->
                SheetRow(Icons.Default.Sell, stringResource(R.string.home_taste_less, GenreNormalizer.displayName(genre))) { onKeep(MixTaste.LessGenre(genre)) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
