package com.stash.feature.home.mixes

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.smartmix.MixIdea
import com.stash.core.data.smartmix.MixLeaning
import com.stash.core.data.smartmix.MixReason
import com.stash.core.model.Track
import com.stash.core.ui.components.LocalMixFeedback
import com.stash.core.ui.components.filterChipEdge
import com.stash.feature.home.R

/**
 * "Why these songs?": a mix's songs, each with why it is there, a heart and "Less of this in mixes"; how far from what the
 * listener knows it goes; and Discovery, the songs its sources named that can't play here. [onSearch] looks one of those up.
 */
@Composable
fun MixSongsScreen(
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenTastes: () -> Unit,
    viewModel: MixSongsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.messages.collect { Toast.makeText(context, context.getString(it, viewModel.state.value?.mix?.name.orEmpty()), Toast.LENGTH_LONG).show() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") { PageHeader(state?.mix?.name.orEmpty(), onBack) }
        val now = state
        if (now == null) {
            item(key = "reading") { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            return@LazyColumn
        }
        item(key = "about") {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(about(now.mix), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                now.leaning?.let { LeaningRow(it, enabled = !now.making, onChoose = viewModel::lean) }
                TextButton(onClick = viewModel::renew, enabled = !now.making) {
                    if (now.making) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (now.making) R.string.home_smart_making else R.string.home_smart_renew))
                }
            }
        }
        itemsIndexed(now.songs, key = { _, s -> s.track.id }) { index, song ->
            WhyRow(song, onPlay = { viewModel.play(index) }, onLike = { viewModel.like(song.track) })
        }
        if (now.ideas.isNotEmpty()) {
            item(key = "ideas") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 4.dp)) {
                    Text(stringResource(R.string.home_ideas_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(
                        stringResource(if (now.mix.params.onPhone) R.string.home_ideas_about_on_phone else R.string.home_ideas_about),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(now.ideas, key = { "idea:" + it.artist + "|" + it.title }) { idea -> IdeaRow(idea, onSearch) }
        }
        item(key = "tastes") {
            TextButton(onClick = onOpenTastes, modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                Text(stringResource(R.string.home_tastes_title))
            }
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
internal fun PageHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.home_back)) }
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    }
}

@Composable
private fun LeaningRow(chosen: MixLeaning, enabled: Boolean, onChoose: (MixLeaning) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (l in MixLeaning.entries) {
            FilterChip(selected = l == chosen, enabled = enabled, onClick = { onChoose(l) }, label = { Text(stringResource(l.label())) }, border = filterChipEdge(selected = l == chosen, enabled = enabled))
        }
    }
}

private fun MixLeaning.label(): Int = when (this) {
    MixLeaning.FAMILIAR -> R.string.home_leaning_familiar
    MixLeaning.BALANCED -> R.string.home_leaning_balanced
    MixLeaning.VARIED -> R.string.home_leaning_varied
}

@Composable
private fun WhyRow(song: MixSong, onPlay: () -> Unit, onLike: () -> Unit) {
    val feedback = LocalMixFeedback.current
    val liked = song.track.stashLikedAt != null
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(song.track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            whyText(song.why, song.track)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onLike) {
            Icon(
                if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = stringResource(if (liked) R.string.home_song_unlike else R.string.home_song_like, song.track.title),
                tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (feedback != null) {
            IconButton(onClick = { feedback.ask(song.track) }) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.home_taste_open, song.track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IdeaRow(idea: MixIdea, onSearch: (String) -> Unit) {
    val label = stringResource(R.string.home_ideas_search, idea.title)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = label) { onSearch(idea.artist + " " + idea.title) }.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(idea.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(idea.artist, idea.reason?.let { reasonText(it) }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Why a song is in a mix, and whether it is new or has been away for long. Null when nothing is known. */
@Composable
private fun whyText(why: MixReason?, track: Track): String? {
    val away = track.lastPlayed?.let { System.currentTimeMillis() - it > AWAY_MS } ?: false
    val also = when {
        why is MixReason.PlayedOften && !away -> null
        away -> stringResource(R.string.home_why_away)
        track.playCount == 0 && why !is MixReason.Liked -> stringResource(R.string.home_why_new)
        else -> null
    }
    return listOfNotNull(why?.let { reasonText(it) }, also).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun reasonText(why: MixReason): String = when (why) {
    is MixReason.BySeed -> stringResource(R.string.home_why_by_seed, why.artist)
    is MixReason.NearArtist -> stringResource(R.string.home_why_near_artist, why.seeds.take(2).joinToString(", "))
    is MixReason.NearSong -> stringResource(R.string.home_why_near_song, why.title)
    is MixReason.SameGenre -> stringResource(R.string.home_why_genre, GenreNormalizer.displayName(why.genre))
    MixReason.Liked -> stringResource(R.string.home_why_liked)
    is MixReason.PlayedOften -> pluralStringResource(R.plurals.home_why_played, why.times, why.times)
    is MixReason.Favourite -> stringResource(R.string.home_why_favourite, why.artist)
}

/** Not heard for two months. */
private const val AWAY_MS = 60L * 24 * 60 * 60 * 1000

/** The way to [MixSongsScreen] from the page of a mix's playlist; nothing on any other playlist. */
@Composable
fun WhyTheseSongsRow(playlistId: Long, onOpen: () -> Unit, modifier: Modifier = Modifier, viewModel: SmartMixesViewModel = hiltViewModel()) {
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    if (mixes.none { it.playlistId == playlistId }) return
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier.clip(shape).border(ButtonDefaults.outlinedButtonBorder(), shape).clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.home_smart_why), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
