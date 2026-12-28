package com.stash.feature.home.mixes

import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.smartmix.MixKind
import com.stash.core.data.smartmix.SmartMix
import com.stash.core.model.MusicSource
import com.stash.core.ui.components.CardRail
import com.stash.core.ui.text.scrollsIfTall
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.home.MixRailCard
import com.stash.feature.home.R
import java.time.LocalDate
import java.time.ZoneId

/**
 * Home's "Mixes": Weekly Mix, Discover Mix, My Taste and a mix for each of the listener's genres, made on the phone
 * (docs/SMART_MIX.md). A tap opens one, a long press opens its sheet. Nothing until there is one.
 */
@Composable
fun SmartMixesSection(onOpen: (playlistId: Long) -> Unit, onWhy: (playlistId: Long) -> Unit, viewModel: SmartMixesViewModel = hiltViewModel()) {
    val all by viewModel.mixes.collectAsStateWithLifecycle()
    val mixes = all.filter { !it.hiddenFromHome }
    if (mixes.isEmpty()) return
    CardRail(title = stringResource(R.string.home_section_smart_mixes)) {
        items(mixes, key = { it.key.toString() }) { SmartMixCard(it, onOpen, onWhy, viewModel, onHome = true) }
    }
    SmartMixToasts(viewModel)
}

/** Status' My Taste: the same mix as on Home, next to what the listener plays. Nothing until it is made. */
@Composable
fun MyTasteSection(onOpen: (playlistId: Long) -> Unit, onWhy: (playlistId: Long) -> Unit, viewModel: SmartMixesViewModel = hiltViewModel()) {
    val all by viewModel.mixes.collectAsStateWithLifecycle()
    val mix = all.firstOrNull { it.key.kind == MixKind.MY_TASTE } ?: return
    CardRail(title = stringResource(R.string.home_section_my_taste)) {
        item(key = mix.key.toString()) { SmartMixCard(mix, onOpen, onWhy, viewModel, onHome = false) }
    }
    SmartMixToasts(viewModel)
}

@Composable
private fun SmartMixToasts(viewModel: SmartMixesViewModel) {
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.messages.collect { Toast.makeText(context, context.getString(it.text, it.mix), Toast.LENGTH_LONG).show() }
    }
}

@Composable
private fun SmartMixCard(mix: SmartMix, onOpen: (Long) -> Unit, onWhy: (Long) -> Unit, viewModel: SmartMixesViewModel, onHome: Boolean) {
    var sheet by remember { mutableStateOf(false) }
    val making by viewModel.making.collectAsStateWithLifecycle()
    MixRailCard(
        title = mix.name,
        artUrl = mix.artUrl,
        source = MusicSource.BOTH,
        note = if (mix.key in making) stringResource(R.string.home_smart_making) else shortNote(mix),
        onClick = { onOpen(mix.playlistId) },
        onLongPress = { sheet = true },
    )
    if (sheet) SmartMixSheet(mix, onOpen, onWhy, viewModel, onHome) { sheet = false }
}

/** The line under a mix's name. */
@Composable
private fun shortNote(mix: SmartMix): String = when (mix.key.kind) {
    MixKind.WEEKLY -> daysOf(LocalContext.current, mix) ?: pluralStringResource(R.plurals.home_tracks_count, mix.songs, mix.songs)
    MixKind.DISCOVER -> stringResource(R.string.home_smart_discover_note)
    MixKind.MY_TASTE -> stringResource(R.string.home_smart_taste_note)
    MixKind.GENRE -> pluralStringResource(R.plurals.home_tracks_count, mix.songs, mix.songs)
}

/** What it is made from, said plainly. */
@Composable
internal fun about(mix: SmartMix): String = when (mix.key.kind) {
    MixKind.WEEKLY -> daysOf(LocalContext.current, mix)?.let { stringResource(R.string.home_smart_weekly_about, it) }.orEmpty()
    MixKind.DISCOVER -> stringResource(R.string.home_smart_discover_about)
    MixKind.MY_TASTE -> stringResource(R.string.home_smart_taste_about)
    MixKind.GENRE -> stringResource(R.string.home_smart_genre_about, GenreNormalizer.displayName(mix.key.genre.orEmpty()))
}

/** The days a Weekly Mix listened to: "19 – 25 Dec". */
internal fun daysOf(context: Context, mix: SmartMix): String? {
    val from = mix.params.from?.let(LocalDate::parse) ?: return null
    val to = mix.params.to?.let(LocalDate::parse) ?: return null
    fun LocalDate.noon() = atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return DateUtils.formatDateRange(context, from.noon(), to.noon(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartMixSheet(
    mix: SmartMix,
    onOpen: (Long) -> Unit,
    onWhy: (Long) -> Unit,
    viewModel: SmartMixesViewModel,
    onHome: Boolean,
    onDismiss: () -> Unit,
) {
    val made = DateUtils.formatDateTime(LocalContext.current, mix.madeAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.scrollsIfTall()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(mix.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(about(mix), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(if (mix.params.onPhone) R.string.home_smart_made_on_phone_at else R.string.home_smart_made_at, made),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(color = StashTheme.extendedColors.glassBorderBright)
            fun then(action: () -> Unit): () -> Unit = { action(); onDismiss() }
            SheetRow(Icons.Default.PlayArrow, stringResource(R.string.home_smart_play), then { viewModel.play(mix) })
            SheetRow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.home_action_open), then { onOpen(mix.playlistId) })
            SheetRow(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.home_smart_why), then { onWhy(mix.playlistId) })
            SheetRow(Icons.Default.Refresh, stringResource(R.string.home_smart_renew), then { viewModel.renew(mix) })
            if (mix.hasEarlier) SheetRow(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.home_smart_earlier), then { viewModel.showEarlier(mix) })
            if (mix.hasLater) SheetRow(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.home_smart_later), then { viewModel.showLater(mix) })
            if (onHome) SheetRow(Icons.Filled.RemoveCircleOutline, stringResource(R.string.home_action_hide_from_home), then { viewModel.hideFromHome(mix) })
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
