package com.stash.core.data.smartmix

import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.recs.Freshness
import javax.inject.Inject

/** What no mix plays: songs the listener blocked, and songs skipped at once again and again. */
class Barred(private val songKeys: Set<String>, private val videoIds: Set<String>) {
    fun has(songKey: String, videoId: String?): Boolean = songKey in songKeys || videoId in videoIds

    operator fun contains(c: MixCandidate): Boolean = has(c.songKey, c.song.videoId)

    companion object {
        val NOTHING = Barred(emptySet(), emptySet())
    }
}

/** Reads [Barred] each time a mix or a station is made. */
class MixLimits @Inject constructor(private val skips: TrackSkipEventDao, private val blocklist: TrackBlocklistDao) {
    internal var now: () -> Long = System::currentTimeMillis

    suspend fun read(): Barred = Barred(
        songKeys = (skips.getEarlySkipBannedCanonicalKeys(BAN_SKIPS, now() - BAN_WINDOW_MS, Freshness.EARLY_SKIP_MS) + blocklist.getAllKeys()).toSet(),
        videoIds = blocklist.getAllYoutubeIds().toSet(),
    )

    private companion object {
        /** Skipped at once this many times in this long, a song is out. */
        const val BAN_SKIPS = 3
        const val BAN_WINDOW_MS = 90L * 24 * 60 * 60 * 1000
    }
}
