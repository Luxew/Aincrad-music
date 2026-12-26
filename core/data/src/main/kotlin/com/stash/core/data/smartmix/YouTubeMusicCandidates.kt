package com.stash.core.data.smartmix

import com.stash.core.common.primaryArtist
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import com.stash.core.model.YouTubeVideoId
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.ArtistProfile
import com.stash.data.ytmusic.model.TrackSummary
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube Music as a mix's source: an artist's page ("Fans might also like" and its songs), a song's Related tab, and
 * what its radio plays after a song that has none.
 *
 * Answers are kept for the day. YouTube answers differently each time it is asked, and a station must open the same all
 * day. Switched off, it gives no ideas; [find] still works, as it only looks up a song that was asked for.
 */
@Singleton
class YouTubeMusicCandidates @Inject constructor(
    private val yt: YTMusicApiClient,
    private val switches: SourceSwitches = SourceSwitches.AllOn,
) : CandidateProvider {

    /** Test seam: the day. */
    internal var today: () -> LocalDate = { LocalDate.now() }

    override val source = MixSource.YOUTUBE_MUSIC

    private val pages = DayCache<ArtistProfile>()
    private val near = DayCache<List<FoundSong>>()

    private suspend fun isOff() = !switches.on(OutsideSource.YOUTUBE_MUSIC)

    override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> =
        page(seed.name, seed.browseId)?.related.orEmpty()
            .mapIndexed { place, a -> RelatedArtist(a.name, (0.9 - place * 0.03).coerceAtLeast(0.3), a.id) }

    override suspend fun relatedSongs(seed: SeedSong): List<FoundSong> {
        if (isOff()) return emptyList()
        val lead = seed.artist.primaryArtist()
        val video = seed.videoId?.takeIf(YouTubeVideoId::isValid) ?: yt.searchCanonicalMatch(lead, seed.title)?.videoId
            ?: return emptyList()
        return near.get(video) {
            yt.getRelatedSongs(video).orEmpty().ifEmpty { yt.startRadio(video)?.tracks.orEmpty() }
                .filter { it.videoId != video }
                .mapIndexed { place, t -> t.found((0.9 - place * 0.02).coerceAtLeast(0.3)) }
                .ifEmpty { null }
        }.orEmpty()
    }

    override suspend fun songsBy(artist: RelatedArtist): List<FoundSong> {
        val wanted = ArtistKey.of(artist.name)
        return page(artist.name, artist.browseId)?.popular.orEmpty()
            .map { if (it.artist.isBlank()) it.copy(artist = artist.name) else it }
            .filter { wanted in ArtistKey.creditKeys(it.artist) }
            .map { it.found(null) }
    }

    override suspend fun find(song: SeedSong): FoundSong? {
        val match = yt.searchCanonicalMatch(song.artist.primaryArtist(), song.title) ?: return null
        return FoundSong(song.artist, song.title, videoId = match.videoId, artUrl = match.thumbnailUrl)
    }

    /** An artist's page; null when there is none under exactly that name, or YouTube didn't answer. */
    private suspend fun page(name: String, browseId: String?): ArtistProfile? {
        if (isOff()) return null
        val key = ArtistKey.of(name)
        return pages.get(key) {
            // The search also gives an artist whose name merely contains this one: not who was asked for.
            val id = browseId ?: yt.resolveArtist(name)?.takeIf { ArtistKey.of(it.name) in ArtistKey.creditKeys(name) }?.id
            id?.let { yt.getArtistPage(it) }?.takeIf { it.name.isNotBlank() }
        }
    }

    private fun TrackSummary.found(closeness: Double?) = FoundSong(
        artist = artist,
        title = title,
        videoId = videoId.takeIf { it.isNotBlank() },
        album = album.orEmpty(),
        artUrl = thumbnailUrl,
        durationMs = (durationSeconds * 1000).toLong(),
        closeness = closeness,
    )

    /** Today's answers. What wasn't answered isn't kept: it is asked again next time. */
    private inner class DayCache<T : Any> {
        private val kept = ConcurrentHashMap<String, Pair<LocalDate, T>>()

        suspend fun get(key: String, ask: suspend () -> T?): T? {
            val day = today()
            kept[key]?.takeIf { it.first == day }?.let { return it.second }
            val answer = ask() ?: return null
            kept.entries.removeIf { it.value.first != day }
            if (kept.size >= MAX_KEPT) kept.clear()
            kept[key] = day to answer
            return answer
        }
    }

    private companion object {
        const val MAX_KEPT = 300
    }
}
