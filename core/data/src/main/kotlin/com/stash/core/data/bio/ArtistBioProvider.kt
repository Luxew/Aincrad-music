package com.stash.core.data.bio

import com.stash.data.ytmusic.model.SocialLink
import com.stash.data.ytmusic.model.SourceCredit

/** One artist as an open encyclopedia has them. */
data class ArtistEntry(
    val entityId: String,
    /** The MusicBrainz ids it gives them: more than one when MusicBrainz holds them twice. */
    val mbids: List<String> = emptyList(),
    /** The title of the article about them in each language ("es"). */
    val articles: Map<String, String> = emptyMap(),
    /** Their own pages: website, Instagram and so on. */
    val links: List<SocialLink> = emptyList(),
    /** The name of their photo's file. */
    val photoFile: String? = null,
    /** How sure it is that this is the artist asked about, 0 to 100. */
    val confidence: Int,
)

/** A text or a picture's address, with where it is from and under what licence. */
data class Credited(val value: String, val credit: SourceCredit)

/** Who an artist is, from an open source that says who wrote it. Nothing here is found by a name alone. */
interface ArtistBioProvider {
    /**
     * The artist that [articleUrl] (the encyclopedia article linked from their page) is about, or that has the
     * MusicBrainz id [mbid]. Null when there is none, when it didn't answer, or when the two point to different artists.
     */
    suspend fun artist(articleUrl: String?, mbid: String?): ArtistEntry?

    /** The opening of the article about [artist], in the reader's language when there is one. */
    suspend fun biography(artist: ArtistEntry): Credited?

    /** The photo of [artist], when its author and licence are known. */
    suspend fun photo(artist: ArtistEntry): Credited?
}
