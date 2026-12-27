package com.stash.feature.library

import androidx.annotation.StringRes
import com.stash.core.ui.util.UiText
import com.stash.core.ui.util.uiText
import com.stash.core.ui.util.writtenText

/**
 * The on-screen name of an active Songs source filter ("FLAC ×" above the list, "No FLAC
 * songs…" when it empties it); null for [SourceFilter.ALL], which filters nothing.
 */
internal fun sourceFilterLabel(filter: SourceFilter): UiText? = when (filter) {
    SourceFilter.ALL -> null
    SourceFilter.YOUTUBE -> writtenText("YouTube")
    SourceFilter.SPOTIFY -> writtenText("Spotify")
    SourceFilter.FLAC -> writtenText("FLAC")
    SourceFilter.NON_FLAC -> uiText(R.string.library_filter_non_flac)
    SourceFilter.DOWNLOADED -> uiText(R.string.library_filter_downloaded)
    // "Online" until 2026-11-01, when the mode itself took that name (Online / Offline).
    SourceFilter.ONLINE -> uiText(R.string.library_filter_not_downloaded)
    SourceFilter.CLOUD -> uiText(R.string.library_filter_cloud)
}

/**
 * The chip above a Songs list narrowed by [filter] ("Showing FLAC only", tap to clear); null for
 * [SourceFilter.ALL]. "Not downloaded" is a phrase, not a name, so it reads as one there.
 */
internal fun activeFilterChipLabel(filter: SourceFilter): UiText? = when (filter) {
    SourceFilter.ONLINE -> uiText(R.string.library_showing_not_downloaded)
    else -> sourceFilterLabel(filter)?.let { uiText(R.string.library_showing_only, it) }
}

/**
 * The empty-state line for a Library tab emptied by the user's own search [query] or source
 * [filter], rather than by an empty library; null when neither is active, so the tab keeps its
 * "Sync your library…" / "Connect a service…" line.
 *
 * Without it, a FLAC filter persisted from days ago (or a search that matched nothing) blamed
 * sync or a missing connection for an empty list the user could fix with one tap.
 *
 * @param noMatch The tab's own line for a search that matched nothing ("No artists match “%1$s”").
 * @param filter Only Songs has one, so the lines that name it speak of songs.
 */
internal fun noMatchMessage(@StringRes noMatch: Int, query: String, filter: SourceFilter = SourceFilter.ALL): UiText? {
    val q = query.trim()
    // "No Not downloaded songs…" doesn't read: this filter is said as a phrase.
    if (filter == SourceFilter.ONLINE) {
        return if (q.isNotEmpty()) uiText(R.string.library_none_not_downloaded_match, q)
        else uiText(R.string.library_none_not_downloaded)
    }
    val label = sourceFilterLabel(filter)
    return when {
        q.isNotEmpty() && label != null -> uiText(R.string.library_none_filter_match, label, q)
        label != null -> uiText(R.string.library_none_filter, label)
        q.isNotEmpty() -> uiText(noMatch, q)
        else -> null
    }
}

/**
 * What the Songs tab says with no songs at all (LibraryEmptyState in LibraryScreen):
 * the body copy and where its main button leads. The three ways music arrives are always named
 * (sync, Search, import from the phone); the main button is Sync once a service is connected and
 * connecting one before that, because Sync now with nothing connected has nothing to fetch.
 *
 * @property connectFirst True: the main button opens Settings › Accounts. False: the Sync tab.
 */
internal data class EmptyLibraryPrompt(
    @StringRes val body: Int,
    @StringRes val primaryLabel: Int,
    val connectFirst: Boolean,
)

internal fun emptyLibraryPrompt(anyServiceConnected: Boolean): EmptyLibraryPrompt =
    if (anyServiceConnected) {
        EmptyLibraryPrompt(
            // Not "songs you download": in Stream only this tab lists every synced song.
            body = R.string.library_empty_body_connected,
            primaryLabel = R.string.library_empty_sync,
            connectFirst = false,
        )
    } else {
        EmptyLibraryPrompt(
            body = R.string.library_empty_body_not_connected,
            primaryLabel = R.string.library_empty_connect,
            connectFirst = true,
        )
    }

/**
 * What Library › Albums says with no album to list. Albums lists saved albums only (owner,
 * 2026-11-02), so it says how one gets there. In Download mode (fully offline) an album is listed
 * once all its songs are on the phone, which is the likelier reason it's empty there.
 */
@StringRes
internal fun albumsEmptyMessage(downloadMode: Boolean): Int =
    if (downloadMode) R.string.library_albums_empty_offline else R.string.library_albums_empty
