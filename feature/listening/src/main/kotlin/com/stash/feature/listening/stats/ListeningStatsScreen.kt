package com.stash.feature.listening.stats

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stash.core.data.db.dao.TopAlbumRow
import com.stash.core.data.db.dao.TopTrackRow
import com.stash.core.data.genre.TopGenres
import com.stash.core.data.listening.ListeningStatsCalculator.Bucket
import com.stash.core.data.listening.ListeningStatsCalculator.Granularity
import com.stash.core.ui.components.bottomChromePadding
import com.stash.core.ui.theme.StashTheme
import com.stash.feature.listening.ListeningLabels
import com.stash.feature.listening.ListeningLabels.capitalized
import com.stash.feature.listening.ListeningWords
import com.stash.feature.listening.listeningWords
import com.stash.feature.listening.R
import com.stash.feature.listening.recap.PastRecap
import com.stash.feature.listening.recap.RecapDoorCard
import com.stash.feature.listening.recap.RecapPeriod
import com.stash.feature.listening.ui.ArtImage
import com.stash.feature.listening.ui.ArtistGlyph
import com.stash.feature.listening.ui.BarTrack
import com.stash.feature.listening.ui.CompactCount
import com.stash.feature.listening.ui.CircleArt
import com.stash.feature.listening.ui.EstimatedFootnote
import com.stash.feature.listening.ui.genreCredit
import com.stash.feature.listening.ui.GenreBar
import com.stash.feature.listening.ui.genreFractions
import com.stash.feature.listening.ui.Gutter
import com.stash.feature.listening.ui.ListenTimeText
import com.stash.feature.listening.ui.ListeningLayout
import com.stash.feature.listening.ui.NumberOverLabel
import com.stash.feature.listening.ui.ListeningTopBar
import com.stash.feature.listening.ui.RangeChips
import com.stash.feature.listening.ui.RankedRow
import com.stash.feature.listening.ui.RefreshTodayEffect
import com.stash.feature.listening.ui.SquareArt
import com.stash.feature.listening.ui.StatsCard
import com.stash.feature.listening.ui.StatsSectionTitle
import com.stash.feature.listening.ui.charts.ListeningBars
import com.stash.feature.listening.ui.charts.ListeningClock
import com.stash.feature.listening.ui.charts.ListeningHeatmap
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Top songs listed on this screen; See all opens the full list. */
private const val SONGS_SHOWN = 5

/**
 * "Your listening" (DESIGN.md Screen 1): for the chosen range, the time listened with its chart,
 * the counts, top artists, songs and albums, when you listen, your days and a few highlights.
 * Under ten listens it shows only the total and one line.
 *
 * Navigation goes out through the callbacks; the app wires them to History, Top, the artist and
 * album pages.
 */
@Composable
fun ListeningStatsScreen(
    onBack: () -> Unit,
    onOpenHistory: (day: Long?) -> Unit,
    onOpenTop: (kind: String, range: String) -> Unit,
    onOpenArtist: (name: String) -> Unit,
    onOpenAlbum: (album: String, artist: String) -> Unit,
    onOpenRecap: (kind: String, year: Int, month: Int) -> Unit = { _, _, _ -> },
    viewModel: ListeningStatsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recap by viewModel.recapOffer.collectAsStateWithLifecycle()
    val pastRecaps by viewModel.pastRecaps.collectAsStateWithLifecycle()
    val selected by viewModel.range.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val taste by viewModel.taste.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val use24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    LaunchedEffect(viewModel, context) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    RefreshTodayEffect(viewModel, viewModel::refreshToday)
    val s = state
    val rangeKey = s.range.key
    val words = listeningWords()
    val seeAll = stringResource(R.string.listening_see_all)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ListeningTopBar(
            title = stringResource(R.string.listening_title),
            onBack = onBack,
            actions = {
                IconButton(onClick = { onOpenHistory(null) }) {
                    Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.listening_history_title))
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomChromePadding(24.dp)),
        ) {
            item(key = "range") {
                RangeChips(selected = selected, onSelect = viewModel::selectRange)
                Text(
                    text = s.days?.let { ListeningLabels.rangeCaption(it.fromDay, it.toDay, s.today, words) }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = StashTheme.extendedColors.textTertiary,
                    modifier = Modifier.padding(start = Gutter, end = Gutter, top = 8.dp),
                )
            }
            recap?.let { offer ->
                item(key = "recap") {
                    RecapDoorCard(
                        offer = offer,
                        eyebrow = androidx.compose.ui.res.stringResource(com.stash.feature.listening.R.string.recap_door_eyebrow_watch),
                        onClick = { onOpenRecap(offer.period.kind, offer.period.year, offer.period.monthArg) },
                        modifier = Modifier.padding(start = Gutter, end = Gutter, top = 16.dp),
                    )
                }
            }
            item(key = "hero") {
                HeroCard(s, onOpenDay = { onOpenHistory(it) })
            }
            if (s.loading) return@LazyColumn
            if (s.coldStart) return@LazyColumn

            item(key = "tiles") { Tiles(s, streak = habits == true) }

            if (s.topArtists.isNotEmpty()) {
                item(key = "artists_title") {
                    StatsSectionTitle(words.text(R.string.listening_top_artists), action = seeAll, onAction = { onOpenTop("artists", rangeKey) })
                }
                // Keyed on the range: a new range's row starts at its #1, not where the last one was scrolled.
                item(key = "artists") { key(s.range) { TopArtistsRow(s.topArtists, onOpenArtist) } }
            }
            if (s.topSongs.isNotEmpty()) {
                item(key = "songs_title") {
                    TopSongsTitle(onPlay = { viewModel.playTopSongs(words) }, onSeeAll = { onOpenTop("songs", rangeKey) })
                }
                itemsIndexed(s.topSongs.take(SONGS_SHOWN), key = { _, r -> "song${r.track.id}" }) { i, row ->
                    TopSongRow(rank = i + 1, row = row, onClick = { viewModel.playTopSong(row.track.id, words) })
                }
            }
            if (s.topAlbums.isNotEmpty()) {
                item(key = "albums_title") {
                    StatsSectionTitle(words.text(R.string.listening_top_albums), action = seeAll, onAction = { onOpenTop("albums", rangeKey) })
                }
                item(key = "albums") { key(s.range) { TopAlbumsRow(s.topAlbums, onOpenAlbum) } }
            }
            // Hidden until enough of the range's listening has a genre (a top genre from a sliver
            // of it would be a guess shown as a fact).
            if (s.topGenres.isShowable) {
                item(key = "genres_title") {
                    StatsSectionTitle(words.text(R.string.listening_top_genres), action = seeAll, onAction = { onOpenTop("genres", rangeKey) })
                }
                item(key = "genres") { GenresCard(s.topGenres) }
            }
            if (habits == true) {
                item(key = "clock_title") { StatsSectionTitle(stringResource(R.string.listening_clock_title)) }
                item(key = "clock") { ClockCard(s, use24Hour) }
            }
            item(key = "days_title") { StatsSectionTitle(stringResource(R.string.listening_days_title)) }
            item(key = "days") { DaysCard(s, streaks = habits == true, onOpenDay = { onOpenHistory(it) }) }
            if (habits == false) item(key = "habits_offer") { HabitsOffer(onTurnOn = viewModel::showHabits) }
            if (s.hasHighlights) {
                item(key = "highlights_title") { StatsSectionTitle(stringResource(R.string.listening_highlights)) }
                item(key = "highlights") { HighlightsCard(s, onOpenDay = { onOpenHistory(it) }) }
            }
            if (taste.isShowable) {
                item(key = "taste_title") { StatsSectionTitle(stringResource(R.string.listening_taste_title)) }
                item(key = "taste") { TasteCard(taste) }
            }
            if (pastRecaps.isNotEmpty()) {
                item(key = "past_recaps_title") { StatsSectionTitle(stringResource(R.string.listening_past_recaps)) }
                item(key = "past_recaps") {
                    PastRecapsRow(pastRecaps, s.today, onOpen = { p -> onOpenRecap(p.kind, p.year, p.monthArg) })
                }
            }
            if (s.estimated) item(key = "footnote") { EstimatedFootnote() }
        }
    }
}

// ── Hero ────────────────────────────────────────────────────────────────────

@Composable
private fun HeroCard(s: ListeningStatsState, onOpenDay: (Long) -> Unit) {
    val words = listeningWords()
    StatsCard(Modifier.padding(start = Gutter, end = Gutter, top = 16.dp)) {
        Text(
            text = words.text(R.string.listening_time_listened),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        if (s.loading) {
            Text(text = " ", style = MaterialTheme.typography.displaySmall)
        } else {
            // Set like Home's week card: the numbers big, their units small; wraps rather than clips.
            ListenTimeText(
                time = ListeningLabels.listenTime(s.totals.listenedMs, words),
                about = s.estimated,
                numberSize = MaterialTheme.typography.displaySmall.fontSize,
            )
        }
        if (!s.loading && s.deltaPercent != null && !s.coldStart) {
            Spacer(Modifier.height(6.dp))
            DeltaPill(s.deltaPercent, ListeningInsights.previousPhrase(s.range, words))
        }
        when {
            s.loading -> Spacer(Modifier.height(132.dp))
            s.coldStart -> {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (s.coversWholeHistory) {
                        words.text(R.string.listening_cold_start, ListeningInsights.COLD_START_PLAYS)
                    } else {
                        words.text(R.string.listening_thin_period)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                Spacer(Modifier.height(16.dp))
                HeroBars(s, onOpenDay)
            }
        }
    }
}

@Composable
private fun DeltaPill(percent: Int, caption: String) {
    val colors = StashTheme.extendedColors
    val (icon, tint) = when {
        percent > 0 -> Icons.AutoMirrored.Rounded.TrendingUp to colors.success
        percent < 0 -> Icons.AutoMirrored.Rounded.TrendingDown to MaterialTheme.colorScheme.onSurfaceVariant
        else -> Icons.AutoMirrored.Rounded.TrendingFlat to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val number = when {
        percent > 0 -> stringResource(R.string.listening_delta_up, percent)
        percent < 0 -> stringResource(R.string.listening_delta_down, -percent)
        else -> stringResource(R.string.listening_delta_same)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$number $caption" },
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(number, style = MaterialTheme.typography.labelMedium, color = tint)
        }
        Spacer(Modifier.width(8.dp))
        Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HeroBars(s: ListeningStatsState, onOpenDay: (Long) -> Unit) {
    val buckets = s.buckets
    if (buckets.isEmpty()) return
    val values = remember(buckets) { buckets.map { it.listenedMs } }
    val peak = remember(values) { values.indices.maxByOrNull { values[it] }?.takeIf { values[it] > 0 } }
    val words = listeningWords()
    val perUnit = when (s.granularity) {
        Granularity.DAY -> R.string.listening_chart_per_day
        Granularity.WEEK -> R.string.listening_chart_per_week
        Granularity.MONTH -> R.string.listening_chart_per_month
    }
    val summary = buildString {
        append(words.text(perUnit))
        s.days?.let { append(", ${ListeningLabels.rangeCaption(it.fromDay, it.toDay, s.today, words)}") }
        if (peak != null) {
            append(". ")
            append(
                words.text(
                    R.string.listening_chart_most,
                    bucketLabel(buckets[peak], s.granularity, s.today, words),
                    ListeningLabels.listenTime(values[peak], words),
                ),
            )
        }
    }
    // A time axis reads oldest to newest left to right in every language: the bars and their
    // labels stay left-to-right in a right-to-left layout too.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Column {
    ListeningBars(
        values = values,
        summary = summary,
        highlight = peak,
        onBarClick = { i -> onOpenDay(minOf(buckets[i].toDay, s.today)) },
        // TalkBack can't tap a bar: each bar with listening is an action in its actions menu.
        barActionLabel = { i ->
            words.text(R.string.listening_open_in_history, bucketLabel(buckets[i], s.granularity, s.today, words))
        },
    )
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(
            bucketLabel(buckets.first(), s.granularity, s.today, words),
            style = MaterialTheme.typography.labelSmall,
            color = StashTheme.extendedColors.textTertiary,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (buckets.last().toDay == s.today && s.granularity == Granularity.DAY) {
                words.text(R.string.listening_day_today)
            } else {
                bucketLabel(buckets.last(), s.granularity, s.today, words)
            },
            style = MaterialTheme.typography.labelSmall,
            color = StashTheme.extendedColors.textTertiary,
        )
    }
    }
    }
}

/** A bar's name: "Oct 11" for a day or the week's first day, "Oct" (+ year) for a month. */
private fun bucketLabel(b: Bucket, g: Granularity, today: Long, words: ListeningWords): String = when (g) {
    Granularity.MONTH -> java.time.LocalDate.ofEpochDay(b.fromDay).let { d ->
        val pattern = if (d.year == java.time.LocalDate.ofEpochDay(today).year) "MMM" else "MMM yyyy"
        d.format(DateTimeFormatter.ofPattern(pattern, words.locale))
    }
    else -> ListeningLabels.shortDay(b.fromDay, today, words)
}

// ── Tiles ───────────────────────────────────────────────────────────────────

/** One number tile: what shows ("12.3K" over "plays") and what TalkBack says ("12,345 plays"). */
private data class StatTile(val value: String, val label: String, val spoken: String)

/**
 * Plays · Songs · Artists · streak (days listened with the streak off) as a 2×2 grid of big-number tiles in one glass card, hairlines
 * between them (owner 2026-11-01: the four-column strip clipped a five-digit play count). Each
 * number is 28 sp Space Grotesk, compacted past 9,999 ("12.3K", [CompactCount]) so it never needs
 * cutting, with its word under it, free to wrap. At a font so large that two tiles a row would
 * squeeze the numbers, the tiles go one per row ([ListeningLayout.statTileColumns]). Artists counts
 * main acts, the same as the Top artists list.
 */
@Composable
private fun Tiles(s: ListeningStatsState, streak: Boolean) {
    val words = listeningWords()
    fun tile(count: Int, label: String, spoken: String = "${CompactCount.full(count.toLong(), words)} $label") =
        StatTile(CompactCount.format(count.toLong(), words), label, spoken)
    val tiles = listOf(
        tile(s.totals.plays, pluralStringResource(R.plurals.listening_stat_plays, s.totals.plays)),
        tile(s.totals.songs, pluralStringResource(R.plurals.listening_stat_songs, s.totals.songs)),
        tile(s.artistCount, pluralStringResource(R.plurals.listening_stat_artists, s.artistCount)),
        if (streak) {
            tile(
                s.currentStreak,
                pluralStringResource(R.plurals.listening_stat_streak, s.currentStreak),
                spoken = ListeningLabels.streak(s.currentStreak, words),
            )
        } else {
            tile(s.totals.days, pluralStringResource(R.plurals.listening_stat_days, s.totals.days))
        },
    )
    BoxWithConstraints(Modifier.padding(start = Gutter, end = Gutter, top = 12.dp).fillMaxWidth()) {
        val columns = ListeningLayout.statTileColumns(maxWidth, LocalDensity.current.fontScale)
        StatsCard(contentPadding = 0.dp) {
            tiles.chunked(columns).forEachIndexed { r, row ->
                if (r > 0) TileRule()
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    row.forEachIndexed { c, t ->
                        if (c > 0) TileDivider()
                        Tile(t, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** The hairline between two tiles side by side. */
@Composable
private fun TileDivider() {
    Box(
        Modifier
            .padding(vertical = 14.dp)
            .width(1.dp)
            .fillMaxHeight()
            .background(StashTheme.extendedColors.glassBorder),
    )
}

/** The hairline between two rows of tiles. */
@Composable
private fun TileRule() {
    Box(
        Modifier
            .padding(horizontal = 14.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(StashTheme.extendedColors.glassBorder),
    )
}

@Composable
private fun Tile(tile: StatTile, modifier: Modifier = Modifier) {
    NumberOverLabel(
        value = tile.value,
        label = tile.label,
        numberStyle = MaterialTheme.typography.displaySmall.copy(fontSize = TileNumberSize, lineHeight = TileNumberLineHeight),
        labelStyle = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .clearAndSetSemantics { contentDescription = tile.spoken }
            .padding(ListeningLayout.TilePadding),
    )
}

/** A tile's number: Space Grotesk Bold (displaySmall's face) a size down, at 28 sp. */
private val TileNumberSize = 28.sp
private val TileNumberLineHeight = 34.sp

// ── Top artists, songs, albums ──────────────────────────────────────────────

@Composable
private fun TopArtistsRow(artists: List<TopArtistUi>, onOpenArtist: (String) -> Unit) {
    val words = listeningWords()
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        // Bottom: the names line up even though #1's circle is bigger.
        verticalAlignment = Alignment.Bottom,
    ) {
        itemsIndexed(artists, key = { _, a -> a.key }) { i, artist ->
            val size: Dp = if (i == 0) 112.dp else 84.dp
            Column(
                modifier = Modifier
                    .width(size)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenArtist(artist.name) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = listOf(
                            words.text(R.string.listening_rank_spoken, i + 1),
                            artist.name,
                            ListeningLabels.plays(artist.plays, words),
                        ).joinToString(", ")
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ArtImage(
                    path = if (artist.photoUrl != null) null else artist.artPath,
                    url = artist.photoUrl ?: artist.artUrl,
                    size = size,
                    shape = CircleArt,
                    placeholder = ArtistGlyph,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    artist.name,
                    style = if (i == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    ListeningLabels.playsShort(artist.plays, words),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TopSongsTitle(onPlay: () -> Unit, onSeeAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter - 4.dp, top = 28.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatsTitleText(stringResource(R.string.listening_top_songs), Modifier.weight(1f))
        PlayPill(onPlay)
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.listening_see_all),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSeeAll).padding(4.dp),
        )
    }
}

@Composable
private fun StatsTitleText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = modifier)
}

/** A small filled "Play" pill. */
@Composable
internal fun PlayPill(onClick: () -> Unit, label: String = stringResource(R.string.listening_play)) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primary) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun TopSongRow(rank: Int, row: TopTrackRow, onClick: () -> Unit) {
    val words = listeningWords()
    RankedRow(
        rank = rank,
        title = row.track.title,
        subtitle = row.track.artist,
        plays = row.plays,
        time = row.listenedMs.takeIf { it > 0 }?.let { ListeningLabels.listenTime(it, words) },
        onClick = onClick,
        art = { ArtImage(row.track.albumArtPath, row.track.albumArtUrl, 48.dp, SquareArt) },
    )
}

@Composable
private fun TopAlbumsRow(albums: List<TopAlbumRow>, onOpenAlbum: (String, String) -> Unit) {
    val words = listeningWords()
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(albums, key = { _, a -> ListeningInsights.albumKey(a.album, a.artist) }) { i, album ->
            Column(
                modifier = Modifier
                    .width(AlbumSize)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenAlbum(album.album, album.artist) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = words.text(
                            R.string.listening_album_spoken, i + 1, album.album, album.artist, ListeningLabels.plays(album.plays, words),
                        )
                    },
            ) {
                Box {
                    ArtImage(album.albumArtPath, album.albumArtUrl, AlbumSize, RoundedCornerShape(10.dp))
                    RankBadge(i + 1, Modifier.align(Alignment.TopStart).padding(6.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text(album.album, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A rank on a cover: a small dark disc with the number, legible on any art. */
@Composable
private fun RankBadge(rank: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Text("$rank", style = MaterialTheme.typography.labelMedium, color = androidx.compose.ui.graphics.Color.White, maxLines = 1, softWrap = false)
    }
}

private val AlbumSize = 132.dp

// ── Past recaps ─────────────────────────────────────────────────────────────

/** Every recap the history holds, as small glass tiles: "October" / "so far · 82 plays". */
@Composable
private fun PastRecapsRow(
    recaps: List<PastRecap>,
    today: Long,
    onOpen: (RecapPeriod) -> Unit,
) {
    val colors = StashTheme.extendedColors
    val words = listeningWords()
    val thisYear = java.time.LocalDate.ofEpochDay(today).year
    LazyRow(
        contentPadding = PaddingValues(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(recaps, key = { _, r -> r.period.kind + r.period.year + "-" + r.period.monthArg }) { _, r ->
            val name = when (val p = r.period) {
                is RecapPeriod.YearOf -> "${p.year}"
                is RecapPeriod.MonthOf -> if (p.year == thisYear) p.name(words) else p.longName(words)
                is RecapPeriod.WeekOf -> p.name(words)
            }
            val plays = ListeningLabels.plays(r.plays, words)
            val line = if (r.period.inProgress(today)) words.text(R.string.listening_past_recap_so_far, plays) else plays
            val spoken = words.text(R.string.listening_past_recap_spoken, name, line)
            Surface(
                onClick = { onOpen(r.period) },
                shape = MaterialTheme.shapes.medium,
                color = colors.glassBackground,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.glassBorder),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken },
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = name.capitalized(words.locale),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

// ── Top genres ──────────────────────────────────────────────────────────────

/** Up to five genres as bars, each "% of your listening" time, with who they come from under them. */
@Composable
private fun GenresCard(top: TopGenres) {
    val genres = top.items
    val fractions = remember(genres) { genreFractions(genres) }
    StatsCard(Modifier.padding(horizontal = Gutter)) {
        genres.forEachIndexed { i, genre ->
            if (i > 0) Spacer(Modifier.height(14.dp))
            GenreBar(
                genre = genre,
                fraction = fractions[i],
                color = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            )
        }
    }
    Text(
        text = genreCredit(top.coverage, top.credit, listeningWords()),
        style = MaterialTheme.typography.bodySmall,
        color = StashTheme.extendedColors.textTertiary,
        modifier = Modifier.padding(start = Gutter, end = Gutter, top = 8.dp),
    )
}

// ── When you listen ─────────────────────────────────────────────────────────

@Composable
private fun ClockCard(s: ListeningStatsState, use24Hour: Boolean) {
    val peak = s.peakHour
    val split = s.daySplit
    val words = listeningWords()
    val labels = remember(use24Hour, words) { listOf(0, 6, 12, 18).map { ListeningLabels.hour(it, use24Hour, words) } }
    val peakText = peak?.let { ListeningLabels.hour(it, use24Hour, words) } ?: "—"
    val summary = listOfNotNull(
        words.text(R.string.listening_clock_spoken),
        peak?.let { words.text(R.string.listening_clock_spoken_peak, peakText) },
        split?.let { words.text(R.string.listening_clock_spoken_parts, it.morning, it.afternoon, it.evening, it.night) },
    ).joinToString(" ")
    StatsCard(Modifier.padding(horizontal = Gutter)) {
        ListeningClock(
            hourly = s.hourly,
            peakHour = peak,
            hourLabels = labels,
            centerTop = words.text(R.string.listening_clock_peak),
            centerValue = peakText,
            summary = summary,
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth().align(Alignment.CenterHorizontally),
        )
        if (split != null) {
            Spacer(Modifier.height(12.dp))
            val parts = listOf(
                R.string.listening_part_morning to split.morning,
                R.string.listening_part_afternoon to split.afternoon,
                R.string.listening_part_evening to split.evening,
                R.string.listening_part_night to split.night,
            )
            val top = parts.maxOf { it.second }
            Row(Modifier.fillMaxWidth()) {
                parts.forEach { (name, pct) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        // The top part in weight as well as colour (the idle accent is near-white).
                        Text(
                            words.text(R.string.listening_percent, pct),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (pct == top) androidx.compose.ui.text.font.FontWeight.Bold else null,
                            color = if (pct == top) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(words.text(name), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ── Your days ───────────────────────────────────────────────────────────────

@Composable
private fun DaysCard(s: ListeningStatsState, streaks: Boolean, onOpenDay: (Long) -> Unit) {
    val words = listeningWords()
    StatsCard(Modifier.padding(horizontal = Gutter)) {
        // Without the streaks, the days listened are already one of the tiles above.
        if (streaks) {
            Row(Modifier.fillMaxWidth()) {
                DayFact(words.text(R.string.listening_streak_current), ListeningLabels.days(s.currentStreak, words), Modifier.weight(1f))
                DayFact(
                    words.text(R.string.listening_streak_longest),
                    ListeningLabels.days(s.longestStreak?.days ?: 0, words),
                    Modifier.weight(1f),
                )
                DayFact(words.text(R.string.listening_days_listened), "${s.totals.days}", Modifier.weight(1f))
            }
        }
        s.busiestDay?.let { busiest ->
            if (streaks) Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StashTheme.extendedColors.glassBackground)
                    .clickable { onOpenDay(busiest.day) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(words.text(R.string.listening_busiest_day), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        ListeningLabels.absoluteDay(busiest.day, s.today, words).capitalized(words.locale),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    ListeningLabels.daySummary(busiest.plays, busiest.listenedMs, words).orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (s.heatmap.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            ListeningHeatmap(
                weeks = s.heatmap,
                summary = words.count(R.plurals.listening_calendar_spoken, s.totals.days),
                dayActionLabel = { day ->
                    words.text(R.string.listening_open_in_history, ListeningLabels.absoluteDay(day, s.today, words))
                },
                onDayClick = onOpenDay,
            )
        }
    }
}

@Composable
private fun DayFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Streaks and hours are off until asked for: what they add, and the button that turns them on. */
@Composable
private fun HabitsOffer(onTurnOn: () -> Unit) {
    StatsCard(Modifier.padding(start = Gutter, end = Gutter, top = 12.dp)) {
        Text(
            stringResource(R.string.listening_habits_offer_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.listening_habits_offer_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onTurnOn, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.listening_habits_offer_turn_on))
        }
    }
}

// ── Your taste over time ─────────────────────────────────────────────────────

/** The last months, newest first: the artist heard most with their part of it, who came next, and the genre when known. */
@Composable
private fun TasteCard(taste: TasteTimeline) {
    val locale = listeningWords().locale
    val monthNames = remember(locale) { DateTimeFormatter.ofPattern("LLLL", locale) }
    StatsCard(Modifier.padding(horizontal = Gutter)) {
        taste.months.asReversed().forEachIndexed { i, m ->
            if (i > 0) Spacer(Modifier.height(16.dp))
            val top = m.artists.first()
            val share = stringResource(R.string.listening_taste_share, percentOf(top.plays, m.plays))
            val rest = m.artists.drop(1).joinToString(", ") { it.name }
            val genre = m.genre?.name
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = m.month.format(monthNames).capitalized(locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = top.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(share, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                BarTrack(
                    fraction = top.share.toFloat(),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (i == 0) 1f else 0.6f),
                    height = 6.dp,
                )
                val line = when {
                    rest.isNotEmpty() && genre != null -> stringResource(R.string.listening_taste_then_genre, rest, genre)
                    rest.isNotEmpty() -> stringResource(R.string.listening_taste_then, rest)
                    else -> genre
                }
                if (line != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        for ((text, shift) in listOf(R.string.listening_taste_rising to taste.rising, R.string.listening_taste_fading to taste.fading)) {
            if (shift == null) continue
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(text, shift.name, (shift.before * 100).roundToInt(), (shift.now * 100).roundToInt()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

// ── Highlights ──────────────────────────────────────────────────────────────

@Composable
private fun HighlightsCard(s: ListeningStatsState, onOpenDay: (Long) -> Unit) {
    StatsCard(Modifier.padding(horizontal = Gutter), contentPadding = 4.dp) {
        s.obsession?.let { o ->
            Highlight(
                label = stringResource(R.string.listening_highlight_on_repeat),
                title = o.track.title,
                line = pluralStringResource(
                    R.plurals.listening_highlight_on_repeat_line, o.plays, o.plays, ListeningLabels.shortDay(o.day, s.today, listeningWords()),
                ),
                art = { ArtImage(o.track.albumArtPath, o.track.albumArtUrl, 52.dp, SquareArt) },
                onClick = { onOpenDay(o.day) },
            )
        }
        s.favourite?.let { f ->
            Highlight(
                label = stringResource(R.string.listening_highlight_favourite),
                title = f.track.title,
                line = pluralStringResource(
                    R.plurals.listening_highlight_favourite_line, f.plays, f.plays, percentOf(s.likedPlays, s.totals.plays),
                ),
                art = { ArtImage(f.track.albumArtPath, f.track.albumArtUrl, 52.dp, SquareArt) },
                onClick = null,
            )
        }
        s.rediscovered?.let { r ->
            val months = (r.awayDays / DAYS_PER_MONTH).coerceAtLeast(1)
            Highlight(
                label = stringResource(R.string.listening_highlight_rediscovered),
                title = r.track.title,
                line = pluralStringResource(R.plurals.listening_highlight_rediscovered_line, months, months, r.plays),
                art = { ArtImage(r.track.albumArtPath, r.track.albumArtUrl, 52.dp, SquareArt) },
                onClick = { onOpenDay(r.returnedDay) },
            )
        }
        if (s.newSongs > 0) {
            val best = s.bestNewFind
            Highlight(
                label = stringResource(R.string.listening_highlight_new),
                title = pluralStringResource(R.plurals.listening_highlight_new_title, s.newSongs, s.newSongs),
                line = best?.let { stringResource(R.string.listening_highlight_new_best, it.track.title, it.track.artist) }
                    ?: stringResource(R.string.listening_highlight_new_plain),
                art = { ArtImage(best?.track?.albumArtPath, best?.track?.albumArtUrl, 52.dp, SquareArt) },
                onClick = null,
            )
        }
        s.mostSkipped?.let { m ->
            Highlight(
                label = stringResource(R.string.listening_highlight_skipped),
                title = m.track.title,
                line = pluralStringResource(R.plurals.listening_highlight_skipped_line, m.skips, m.skips),
                art = { ArtImage(m.track.albumArtPath, m.track.albumArtUrl, 52.dp, SquareArt) },
                onClick = null,
            )
        }
    }
}

/** [part] of [whole] in whole percent, at least 1 for any part at all. */
private fun percentOf(part: Int, whole: Int): Int =
    if (part <= 0 || whole <= 0) 0 else (part * 100f / whole).roundToInt().coerceIn(1, 100)

/** Months away, as a round number of thirty days. */
private const val DAYS_PER_MONTH = 30

@Composable
private fun Highlight(
    label: String,
    title: String,
    line: String,
    art: @Composable () -> Unit,
    onClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        art()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
