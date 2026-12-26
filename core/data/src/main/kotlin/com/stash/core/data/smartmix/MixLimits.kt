package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.db.dao.MixTasteDao
import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.Freshness
import com.stash.core.data.recs.SongKey
import javax.inject.Inject

/**
 * What no mix plays: songs the listener blocked or said no to, songs skipped at once again and again, and artists they
 * don't want recommended. And what a mix plays less, because they asked.
 */
data class Barred(
    private val songKeys: Set<String>,
    private val videoIds: Set<String>,
    /** By [ArtistKey]. */
    private val artists: Set<String> = emptySet(),
    val lessArtists: Set<String> = emptySet(),
    private val lessGenres: Set<String> = emptySet(),
) {
    fun has(songKey: String, videoId: String?): Boolean = songKey in songKeys || videoId in videoIds

    /** Whether someone named in [credit] is an artist not to recommend. */
    fun hasArtist(credit: String): Boolean = artists.isNotEmpty() && ArtistKey.creditKeys(credit).any { it in artists }

    operator fun contains(c: MixCandidate): Boolean = has(c.songKey, c.song.videoId) || hasArtist(c.song.artist)

    /** What asking for less takes off a song's score. */
    fun lean(artist: String, genres: Map<String, Double>): Double {
        val byArtist = if (ArtistKey.of(artist.primaryArtist()) in lessArtists) LESS else 0.0
        val byGenre = if (lessGenres.isEmpty()) 0.0 else LESS * (genres.filterKeys { it in lessGenres }.values.maxOrNull() ?: 0.0)
        return -maxOf(byArtist, byGenre)
    }

    /** How much of an artist's turn is left, by its [ArtistKey]: all of it, a part or none. */
    fun share(artistKey: String): Double = when (artistKey) {
        in artists -> 0.0
        in lessArtists -> LESS_SHARE
        else -> 1.0
    }

    /** A genre the listener wants less of doesn't get a mix of its own. */
    fun wants(genre: String): Boolean = genre !in lessGenres

    companion object {
        val NOTHING = Barred(emptySet(), emptySet())

        /** As much as the whole share of the genre in a score: such a song enters when there is little else. */
        const val LESS = 0.2
        const val LESS_SHARE = 0.3
    }
}

/** Reads [Barred] each time a mix is made, and each time a radio goes on. */
class MixLimits @Inject constructor(
    private val skips: TrackSkipEventDao,
    private val blocklist: TrackBlocklistDao,
    private val tastes: MixTasteDao,
) {
    internal var now: () -> Long = System::currentTimeMillis

    suspend fun read(): Barred {
        val said = tastes.all().mapNotNull { MixTaste.of(it) }
        return Barred(
            songKeys = (
                skips.getEarlySkipBannedCanonicalKeys(BAN_SKIPS, now() - BAN_WINDOW_MS, Freshness.EARLY_SKIP_MS) + blocklist.getAllKeys() +
                    said.filterIsInstance<MixTaste.NotSong>().map { SongKey.of(it.artist, it.title) }
                ).toSet(),
            videoIds = blocklist.getAllYoutubeIds().toSet(),
            artists = said.filterIsInstance<MixTaste.NotArtist>().mapTo(HashSet()) { ArtistKey.of(it.name) },
            lessArtists = said.filterIsInstance<MixTaste.LessArtist>().mapTo(HashSet()) { ArtistKey.of(it.name) },
            lessGenres = said.filterIsInstance<MixTaste.LessGenre>().mapTo(HashSet()) { it.genre },
        )
    }

    private companion object {
        /** Skipped at once this many times in this long, a song is out. */
        const val BAN_SKIPS = 3
        const val BAN_WINDOW_MS = 90L * 24 * 60 * 60 * 1000
    }
}
