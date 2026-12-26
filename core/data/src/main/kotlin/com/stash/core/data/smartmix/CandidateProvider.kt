package com.stash.core.data.smartmix

import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.model.MusicSource
import com.stash.core.model.Track
import com.stash.core.model.YouTubeVideoId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** Where a mix can get its ideas from. */
enum class MixSource { LIBRARY, YOUTUBE_MUSIC, LISTENBRAINZ, MUSICBRAINZ }

/** An artist a mix starts from, and how much it counts next to the others. [browseId]: its YouTube Music page, when known. */
data class SeedArtist(val name: String, val weight: Double = 1.0, val browseId: String? = null)

/** A song a mix starts from. */
data class SeedSong(val title: String, val artist: String, val videoId: String? = null)

/**
 * An artist near a seed. [closeness] is 0..1; [browseId] saves looking its YouTube Music page up again, and [mbid] is its
 * id on MusicBrainz, when the source said.
 */
data class RelatedArtist(val name: String, val closeness: Double, val browseId: String? = null, val mbid: String? = null)

/**
 * A song a source named. It can play when it is in the library ([track]) or has a video ([videoId]).
 * [closeness] is how near the seed the source puts it, 0..1, or null when the source doesn't say.
 */
data class FoundSong(
    val artist: String,
    val title: String,
    val track: Track? = null,
    val videoId: String? = null,
    val album: String = "",
    val artUrl: String? = null,
    val durationMs: Long = 0L,
    val closeness: Double? = null,
) {
    /** The listener's own copy, or the video as something to stream. */
    fun asTrack(): Track = track ?: videoId.orEmpty().let { video ->
        Track(
            id = video.hashCode().toLong(),
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            albumArtUrl = artUrl ?: video.takeIf(YouTubeVideoId::isValid)?.let { "https://i.ytimg.com/vi/$it/maxresdefault.jpg" },
            youtubeId = video,
            source = MusicSource.YOUTUBE,
            isStreamable = true,
        )
    }
}

/** What a source answers in time: nothing when it fails, null when it is slow. */
internal suspend fun <T> inTime(atMostMs: Long, question: suspend () -> List<T>): List<T>? = try {
    withTimeoutOrNull(atMostMs) { question() }
} catch (e: CancellationException) {
    currentCoroutineContext().ensureActive()
    emptyList() // The source gave up by itself.
} catch (e: Exception) {
    emptyList()
}

/**
 * A place a mix's songs and artists can come from: the library on the phone, YouTube Music, ListenBrainz.
 *
 * Every answer is optional. A source that is down, paused or knows nothing gives an empty list and never throws, and a
 * mix is built from what the others said: with all of them down, from the library alone. Only names and public ids are
 * sent to a source, never what was listened to.
 */
interface CandidateProvider {
    val source: MixSource

    /** Artists near [seed], the nearest first. */
    suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = emptyList()

    /** Songs near [seed], the nearest first. */
    suspend fun relatedSongs(seed: SeedSong): List<FoundSong> = emptyList()

    /** Songs by [artist], the best known first. */
    suspend fun songsBy(artist: RelatedArtist): List<FoundSong> = emptyList()

    /** Songs by [artist] this source can only name, the best known first: ideas, when no one else has them. */
    suspend fun namedSongsBy(artist: RelatedArtist): List<FoundSong> = emptyList()

    /** [song] itself as something that can play, or null. */
    suspend fun find(song: SeedSong): FoundSong? = null
}
