package com.stash.core.data.identity

import com.stash.core.data.db.dao.ArtistGenreDao
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.db.entity.ArtistGenreEntity
import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.genre.GenreNormalizer
import com.stash.core.data.genre.WeightedGenreCodec
import com.stash.core.data.lastfm.LastFmTag
import com.stash.core.data.musicbrainz.MusicBrainzClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The tags of the library's songs and the genres of its artists, from MusicBrainz, for the songs [IdentityResolver] has
 * placed. Asked for by id, [IDS_AT_ONCE] in one request, so a name two artists share never mixes their genres.
 *
 * An answer without tags never takes away the ones there are, and songs with tags from Last.fm keep them.
 */
@Singleton
class LibraryTags @Inject constructor(
    private val musicBrainz: MusicBrainzClient,
    private val identities: SongIdentityDao,
    private val genres: ArtistGenreDao,
) {
    /** Test seam for "now". */
    internal var clock: () -> Long = System::currentTimeMillis

    /** The daily run and the one a screen asks for take turns: the second finds nothing left to ask. */
    private val running = Mutex()

    /** Tags the songs that are due, for as long as [mayGoOn]. False when MusicBrainz didn't answer. */
    suspend fun songs(mayGoOn: () -> Boolean): Boolean = running.withLock {
        val byArtist = HashMap<String, List<LastFmTag>>()
        for (songs in identities.songsToTag(clock() - ASK_AGAIN_MS).chunked(IDS_AT_ONCE)) {
            if (!mayGoOn()) break
            val recordings = musicBrainz.searchRecordings(byIds("rid", songs.map { it.recordingId }.distinct()))
                ?.let { MusicBrainzTags.byId(it, "recordings") } ?: return false
            val artists = songs.mapNotNull { it.artistId }.distinct() - byArtist.keys
            if (artists.isNotEmpty()) byArtist += artistTags(artists) ?: return false

            val now = clock()
            val rows = songs.flatMap { song ->
                MusicBrainzTags.rows(song.id, recordings[song.recordingId], song.artistId?.let(byArtist::get).orEmpty(), now)
            }
            identities.saveTags(songs.map { it.id }, rows, now)
        }
        true
    }

    /**
     * Genres for Top genres and "Sort by Genre": the artists that are due, the most listened first, whose id is known
     * from a song of theirs in the library. The others are left alone, as nothing was asked about them. False when
     * MusicBrainz didn't answer.
     */
    suspend fun artists(mayGoOn: () -> Boolean): Boolean = running.withLock {
        val ids = identities.artistKeysWithIds().groupBy({ it.artistKey }, { it.artistId })
        if (ids.isEmpty()) return true
        val due = genres.missingArtists(Int.MAX_VALUE, clock())
            // Two ids under one name are two artists, and the name doesn't say which one was heard.
            .mapNotNull { name -> ids[identityKey(name)]?.singleOrNull()?.let { name to it } }
        for (batch in due.chunked(IDS_AT_ONCE)) {
            if (!mayGoOn()) break
            val tags = artistTags(batch.map { it.second }.distinct()) ?: return false
            genres.upsertAll(batch.map { (name, id) -> genreRow(name, id, tags[id].orEmpty()) })
        }
        true
    }

    /** Each artist's tags, empty for one that has none or is no longer there; null when MusicBrainz didn't answer. */
    private suspend fun artistTags(ids: List<String>): Map<String, List<LastFmTag>>? {
        val found = MusicBrainzTags.byId(musicBrainz.searchArtistsByIds(ids) ?: return null, "artists")
        return ids.associateWith { id -> found[id]?.let(MusicBrainzTags::tagsOf).orEmpty() }
    }

    private suspend fun genreRow(name: String, artistId: String, tags: List<LastFmTag>): ArtistGenreEntity {
        val now = clock()
        val top = GenreNormalizer.topGenres(tags)
        // No genre: the ones there are stay, with where they came from, and it is asked again after a while.
        if (top.isEmpty()) {
            genres.get(name)?.takeIf { it.status == ArtistGenreEntity.STATUS_TAGGED }?.let { return it.copy(fetchedAt = now) }
        }
        return ArtistGenreEntity(
            artistName = name,
            genres = WeightedGenreCodec.encode(top),
            status = if (top.isEmpty()) ArtistGenreEntity.STATUS_UNTAGGABLE else ArtistGenreEntity.STATUS_TAGGED,
            fetchedAt = now,
            source = SongIdentityEntity.MUSICBRAINZ,
            sourceId = artistId,
        )
    }

    internal companion object {
        /** Ids in one request: the answer holds a hundred entities, and forty ids make an address of some 1,700 characters. */
        const val IDS_AT_ONCE = 40

        /** Tags change slowly: a song is asked about again after half a year. */
        const val ASK_AGAIN_MS = 180L * 24 * 3_600_000

        /** A search for entities by their ids: `rid:(a OR b)`. */
        fun byIds(field: String, ids: List<String>): String = "$field:(${ids.joinToString(" OR ")})"
    }
}
