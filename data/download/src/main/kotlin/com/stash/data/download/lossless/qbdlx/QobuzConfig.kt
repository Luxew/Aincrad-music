package com.stash.data.download.lossless.qbdlx

/**
 * Aincrad has no authorized Qobuz client. The same build policy covers the anonymous
 * catalog, account access and playback. A saved preference or login cannot opt in.
 */
class QobuzConfig internal constructor(val enabled: Boolean) {
    companion object {
        val DEFAULT = QobuzConfig(enabled = false)
    }
}
