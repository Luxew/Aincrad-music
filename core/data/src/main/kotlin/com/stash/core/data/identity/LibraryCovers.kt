package com.stash.core.data.identity

import android.util.Log
import com.stash.core.data.backcover.CaaListing
import com.stash.core.data.backcover.CoverArtArchiveClient
import com.stash.core.data.db.dao.PlaylistDao
import com.stash.core.data.db.dao.SongIdentityDao
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The cover of the album a song came from, from the Cover Art Archive, for library songs with none or with a frame of a
 * YouTube video in its place. Asked for by the release's id, and only when that release is the song's own album, so a
 * cover is never a guess. When the archive has none, the song stays as it was.
 *
 * The address kept with the song is the archive's: it says where the picture comes from. Its rights are its owners'.
 */
@Singleton
class LibraryCovers @Inject constructor(
    private val archive: CoverArtArchiveClient,
    private val identities: SongIdentityDao,
    private val playlists: PlaylistDao,
) {
    /** Test seam for "now". */
    internal var clock: () -> Long = System::currentTimeMillis

    /** Looks for the covers that are due, album by album, for as long as [mayGoOn] and the archive answers. */
    suspend fun fill(mayGoOn: () -> Boolean) {
        var filled = 0
        var silent = 0
        val albums = identities.songsToCover(clock() - ASK_AGAIN_MS).groupBy { it.releaseId to it.releaseGroupId }
        for ((album, songs) in albums) {
            if (!mayGoOn() || silent == MAX_SILENT) break
            val answer = coverOf(album.first, album.second)
            if (answer == null) {
                // Not asked, as far as its songs go: they come back next time.
                silent++
                continue
            }
            silent = 0
            identities.saveCover(songs.map { it.id }, answer.url, clock())
            if (answer.url != null) filled += songs.size
        }
        if (filled > 0) refreshMixCovers()
        Log.i(TAG, "found the cover of $filled songs")
    }

    /** What the archive said: the cover's address, or null when it has none. */
    private class Answer(val url: String?)

    /** The front cover of the release, or of its album when the release has none; null when the archive didn't answer. */
    private suspend fun coverOf(releaseId: String?, releaseGroupId: String?): Answer? {
        val ofRelease = releaseId?.let { archive.release(it) ?: return null }?.front()
        val url = ofRelease ?: releaseGroupId?.let { archive.releaseGroup(it) ?: return null }?.front()
        return Answer(url)
    }

    /** The front cover at the size covers are kept in; the app asks for a bigger one where it is drawn bigger. */
    private fun CaaListing.front(): String? =
        images.firstOrNull { it.front }?.url?.replace("-1200.jpg", "-500.jpg")

    /** A mix's cover is made of its songs' when it is built: once more, now that they have theirs. */
    private suspend fun refreshMixCovers() {
        try {
            playlists.getStashMixPlaylistIds().forEach { playlists.refreshMixCover(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "couldn't rebuild the mix covers", e)
        }
    }

    internal companion object {
        private const val TAG = "LibraryCovers"

        /** Albums in a row the archive didn't answer for, before leaving the rest for the next run. */
        const val MAX_SILENT = 3

        /** An album may get a cover any day, but rarely this week. */
        const val ASK_AGAIN_MS = 90L * 24 * 3_600_000
    }
}
