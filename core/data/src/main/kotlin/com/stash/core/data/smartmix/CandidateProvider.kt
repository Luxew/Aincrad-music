package com.stash.core.data.smartmix

import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.model.Track

/** Where a mix can get its ideas from. */
enum class MixSource { LIBRARY, YOUTUBE_MUSIC, LISTENBRAINZ }

/** An artist a mix starts from, and how much it counts next to the others. [browseId]: its YouTube Music page, when known. */
data class SeedArtist(val name: String, val weight: Double = 1.0, val browseId: String? = null)

/** A song a mix starts from. */
data class SeedSong(val title: String, val artist: String, val videoId: String? = null)

/** An artist near a seed. [closeness] is 0..1; [browseId] saves looking its YouTube Music page up again. */
data class RelatedArtist(val name: String, val closeness: Double, val browseId: String? = null)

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
)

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

    /** [song] itself as something that can play, or null. */
    suspend fun find(song: SeedSong): FoundSong? = null
}
