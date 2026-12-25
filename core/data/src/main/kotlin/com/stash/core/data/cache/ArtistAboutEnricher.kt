package com.stash.core.data.cache

import com.stash.core.data.bio.ArtistBioProvider
import com.stash.core.data.bio.Credited
import com.stash.core.data.identity.SongIdentities
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.data.musicbrainz.mapSocials
import com.stash.data.spotify.SpotifyLibrary
import com.stash.data.ytmusic.model.ArtistAbout
import com.stash.data.ytmusic.model.ArtistProfile
import com.stash.data.ytmusic.model.SocialLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** The About of the artist a YouTube page is about; null when nothing was found. */
interface ArtistAboutEnricher { suspend fun enrich(page: ArtistProfile): ArtistAbout? }

/** No-op default so ArtistCache's existing test constructions keep compiling
 *  (mirrors NoopDiscographySupplement). */
class NoopArtistAboutEnricher : ArtistAboutEnricher {
    override suspend fun enrich(page: ArtistProfile): ArtistAbout? = null
}

class RealArtistAboutEnricher @Inject constructor(
    private val bios: ArtistBioProvider,
    private val identities: SongIdentities,
    private val mb: MusicBrainzClient,
    private val spotify: SpotifyLibrary,
) : ArtistAboutEnricher {
    override suspend fun enrich(page: ArtistProfile): ArtistAbout? = coroutineScope {
        // Spotify's photos and monthly listeners alongside the bio, on a leash of their own: a slow
        // answer costs them, never the bio. Its calls end with the coroutine (cancellable = true).
        val visuals = async { withTimeoutOrNull(VISUALS_TIMEOUT_MS) { spotify.getArtistVisuals(page.name) } }
        // The bio, links and photo within their own bound, so a slow source never costs Spotify's
        // part: ArtistCache drops the whole enrich past its 4 s (review on #770: a cold visit then
        // cached YouTube's 574K for 6 h, and a refresh swapped 1.7M for it).
        val found = findWithin(page, TEXT_TIMEOUT_MS) { visuals.await()?.gallery.isNullOrEmpty() }
        val photos = visuals.await()
        ArtistAbout(
            bio = found.bio?.value,
            bioCredit = found.bio?.credit,
            socials = found.socials,
            photoUrl = found.photo?.value,
            photoCredit = found.photo?.credit,
            gallery = photos?.gallery.orEmpty(),
            headerUrl = photos?.headerUrl,
            // Spotify's monthly listeners ride on the photos' answer; the hero shows them over YouTube's.
            monthlyListeners = photos?.monthlyListeners,
            topTrackTitles = photos?.topTrackTitles.orEmpty(),
        ).takeIf { it.hasSection || it.monthlyListeners != null }
    }

    /** What was found; written by the lookup in [findWithin], read when its wait ends. */
    private class Found {
        @Volatile var bio: Credited? = null
        @Volatile var photo: Credited? = null
        @Volatile var socials: List<SocialLink> = emptyList()
    }

    /**
     * The bio, the links and the photo: what of them is in within [timeoutMs], in that order of
     * worth. Who the artist is comes from the article YouTube links on the page, or from a song of
     * theirs the library and the page share; never from the name. MusicBrainz is asked for the
     * links only when the encyclopedia has none: it takes 1–7 s, one call a second, on a gate
     * shared with the back covers and the library.
     *
     * The lookup runs outside this coroutine's scope (the caller's dispatcher, not its Job), so a
     * call that is slow to give up doesn't hold the page: past the bound this returns with what
     * had been found, and the lookup is cancelled.
     */
    private suspend fun findWithin(page: ArtistProfile, timeoutMs: Long, wantsPhoto: suspend () -> Boolean): Found {
        val found = Found()
        val lookup = CoroutineScope(currentCoroutineContext().minusKey(Job) + Job()).launch {
            try {
                val mbid = identities.artistOnPage(page.name, page.titles())
                val artist = bios.artist(page.wikipediaUrl, mbid)
                if (artist != null) {
                    found.socials = artist.links
                    found.bio = bios.biography(artist)
                    if (wantsPhoto()) found.photo = bios.photo(artist)
                }
                val known = mbid ?: artist?.mbids?.singleOrNull()
                if (found.socials.isEmpty() && known != null) {
                    found.socials = mb.lookupUrlRels(known)?.let(::mapSocials).orEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Best effort, like the rest of About: a root coroutine must not throw (it would crash).
            }
        }
        if (withTimeoutOrNull(timeoutMs) { lookup.join() } == null) lookup.cancel()
        return found
    }

    /** Every song and record the page shows. */
    private fun ArtistProfile.titles(): List<String> =
        popular.map { it.title } + albums.map { it.title } + singles.map { it.title }

    internal companion object {
        /** Under ArtistCache's 4 s for the whole enrich: a search and an overview, each ~0.5 s. */
        const val VISUALS_TIMEOUT_MS = 3_500L

        /** The bio and links: under ArtistCache's 4 s, so the enrich always answers in time. */
        const val TEXT_TIMEOUT_MS = 3_300L
    }
}
