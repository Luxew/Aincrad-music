package com.stash.feature.nowplaying

import com.stash.core.model.DownloadStatus
import com.stash.core.model.DownloadWaitReason
import com.stash.core.ui.util.UiText
import com.stash.core.ui.util.uiText

/** Where a download started from Now Playing has got to, as far as its ring around ⋮ cares. */
internal enum class DownloadWatch {
    /** Waiting or downloading: the ring keeps turning. */
    RUNNING,

    /** The file landed. */
    DONE,
    FAILED,

    /** Cancelled (from the Downloads screen, or a playlist's Download switch going off). */
    CANCELLED,

    /** Held until a lossless source can serve it (strict lossless, no fallback). */
    WAITING_FOR_LOSSLESS,

    /** The queue row went away (the song was blocked, or its download removed). */
    GONE,
}

/** What the queue row's [status] says about the download; null (no row) is [DownloadWatch.GONE]. */
internal fun downloadWatchOf(status: DownloadStatus?): DownloadWatch = when (status) {
    null -> DownloadWatch.GONE
    DownloadStatus.PENDING, DownloadStatus.IN_PROGRESS -> DownloadWatch.RUNNING
    DownloadStatus.COMPLETED -> DownloadWatch.DONE
    DownloadStatus.FAILED -> DownloadWatch.FAILED
    DownloadStatus.SKIPPED -> DownloadWatch.CANCELLED
    DownloadStatus.WAITING_FOR_LOSSLESS -> DownloadWatch.WAITING_FOR_LOSSLESS
}

/**
 * The short message for a download that stopped without its file, or null: a
 * finished one speaks for itself (the ring goes, the Download action flips), and
 * one whose row is gone was removed on purpose.
 */
internal fun downloadWatchMessage(
    watch: DownloadWatch,
    title: String,
    reason: DownloadWaitReason? = null,
): UiText? = when (watch) {
    DownloadWatch.FAILED -> uiText(R.string.np_msg_download_failed, title)
    // Why it waits, from its own queue row.
    DownloadWatch.WAITING_FOR_LOSSLESS -> when (reason) {
        DownloadWaitReason.AAC -> uiText(R.string.np_msg_download_waits_aac, title)
        DownloadWaitReason.RESET -> uiText(R.string.np_msg_download_waits_reset, title)
        DownloadWaitReason.TIDAL_BUSY -> uiText(R.string.np_msg_download_waits_tidal, title)
        DownloadWaitReason.FALLBACK -> uiText(R.string.np_msg_download_waits_fallback, title)
        DownloadWaitReason.LOSSLESS, null -> uiText(R.string.np_msg_download_waits_lossless, title)
    }
    DownloadWatch.CANCELLED -> uiText(R.string.np_msg_download_cancelled, title)
    DownloadWatch.RUNNING, DownloadWatch.DONE, DownloadWatch.GONE -> null
}
