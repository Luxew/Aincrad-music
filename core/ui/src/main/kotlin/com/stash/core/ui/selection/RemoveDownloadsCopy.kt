package com.stash.core.ui.selection

import com.stash.core.ui.R
import com.stash.core.ui.util.UiText
import com.stash.core.ui.util.uiPlural
import com.stash.core.ui.util.uiText

/**
 * Whether a batch "Remove download" of [count] songs must be confirmed first. One song is the
 * same one-tap action the track sheet offers; more than one (up to a whole "Select all") deletes
 * files that can take hours to fetch again, and sat one mis-tap away from Delete, which was
 * already confirmed.
 */
fun removeDownloadsNeedsConfirm(count: Int): Boolean = count > 1

/** Title of the shared batch "Remove download" confirmation, e.g. "Remove 12 downloads?". */
fun removeDownloadsTitle(count: Int): UiText = uiPlural(R.plurals.remove_downloads_title, count)

/**
 * Body of the batch "Remove download" confirmation. Names the space freed when the rows know
 * their file sizes ([totalBytes] > 0), and says what the user keeps: the songs stay in their
 * playlists and can still stream, they just stop playing offline.
 */
fun removeDownloadsBody(totalBytes: Long): UiText =
    if (totalBytes > 0) uiText(R.string.remove_downloads_body_size, formatDownloadBytes(totalBytes)) else uiText(R.string.remove_downloads_body)

/** "850.0 MB", "1.2 GB": one decimal over B/KB/MB/GB/TB by powers of 1024. */
internal fun formatDownloadBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
}
