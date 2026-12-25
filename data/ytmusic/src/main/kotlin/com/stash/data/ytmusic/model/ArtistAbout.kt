package com.stash.data.ytmusic.model

import kotlinx.serialization.Serializable

/** One external link. [kind] is a free string (e.g. "instagram","x","youtube",
 *  "website") — NOT an enum, so a value written by a newer app build never
 *  crashes an older build's cache decode. UI maps known kinds to icons. */
@Serializable
data class SocialLink(val kind: String, val url: String)

/**
 * Where a text or a photo that isn't ours is from. Shown beside it with a link: the licences of Wikipedia and Wikimedia
 * Commons ask for the author, the source and the licence by name.
 */
@Serializable
data class SourceCredit(
    /** "Wikipedia", "Wikimedia Commons": a name, written the same in every language. */
    val source: String,
    /** The very article, or the photo's own page. */
    val url: String,
    val license: String? = null,
    val licenseUrl: String? = null,
    /** Who took the photo. An article's authors are its page's history, one tap from [url]. */
    val author: String? = null,
    /** The language of a text ("es"). */
    val language: String? = null,
    /** The artist's id at the source (Wikidata's). */
    val entityId: String? = null,
    /** How sure it is that this is about the artist, 0 to 100. */
    val confidence: Int = 0,
    /** When it was read, in epoch milliseconds. */
    val readAt: Long = 0L,
)

/** Spotify-style "About" data. All fields optional; the enricher returns `null`
 *  (not an empty instance) when nothing was found. The About section shows only
 *  when [hasSection]: a listener count alone is the hero's, not a section's. */
@Serializable
data class ArtistAbout(
    val bio: String? = null,
    val socials: List<SocialLink> = emptyList(),
    val photoUrl: String? = null, // upgrade only; UI coalesces with avatarUrl
    /** Where [bio] is from. Null in profiles cached while Last.fm wrote it. */
    val bioCredit: SourceCredit? = null,
    /** Where [photoUrl] is from. */
    val photoCredit: SourceCredit? = null,
    /** The artist's photo gallery (Spotify), shown as a row in About. */
    val gallery: List<String> = emptyList(),
    /** A wide header photo (Spotify): the banner when YouTube's page has none. */
    val headerUrl: String? = null,
    /**
     * Spotify's monthly listeners (unique listeners over the last 28 days), from the same
     * `queryArtistOverview` answer as [gallery]. Shown in the hero, not in About; it wins over
     * YouTube's [ArtistProfile.monthlyAudience]. Null when Spotify is not connected, has no single
     * exact match, or the profile was cached before this field existed.
     */
    val monthlyListeners: Long? = null,
    /**
     * The titles of the Spotify artist's top tracks, from the same answer: [monthlyListeners]
     * counts only when one of them is on YouTube's Popular shelf (a namesake shares the name,
     * not the songs). Empty in profiles cached before this field existed.
     */
    val topTrackTitles: List<String> = emptyList(),
) {
    /** Whether the About section has anything of its own to show (everything but [monthlyListeners]). */
    val hasSection: Boolean
        get() = bio != null || socials.isNotEmpty() || photoUrl != null || gallery.isNotEmpty() || headerUrl != null
}
