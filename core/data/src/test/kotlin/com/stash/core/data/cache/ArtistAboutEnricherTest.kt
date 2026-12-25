package com.stash.core.data.cache

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.bio.ArtistBioProvider
import com.stash.core.data.bio.ArtistEntry
import com.stash.core.data.bio.Credited
import com.stash.core.data.identity.SongIdentities
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.data.spotify.SpotifyApiClient
import com.stash.data.spotify.SpotifyArtistVisuals
import com.stash.data.ytmusic.model.ArtistProfile
import com.stash.data.ytmusic.model.SocialLink
import com.stash.data.ytmusic.model.SourceCredit
import com.stash.data.ytmusic.model.TrackSummary
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doSuspendableAnswer
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock

/** What an artist's About is made of, where each part is from, and what a slow source costs. */
class ArtistAboutEnricherTest {

    private val credit = SourceCredit(source = "Wikipedia", url = "https://es.wikipedia.org/wiki/A", entityId = "Q1")
    private val instagram = SocialLink("instagram", "https://www.instagram.com/a/")
    private val entry = ArtistEntry("Q1", mbids = listOf("m1"), links = listOf(instagram), photoFile = "A.jpg", confidence = 100)

    /** The encyclopedia: what it has, what it was asked, and how long each answer takes. */
    private class FakeBios(
        val artist: ArtistEntry?,
        val bio: Credited? = null,
        val photo: Credited? = null,
        val delayMs: Long = 0L,
        /** A call that can't be given up. */
        val blocks: Boolean = false,
    ) : ArtistBioProvider {
        val asked = ArrayList<String>()

        private suspend fun <T> answer(what: String, value: T): T {
            asked += what
            if (blocks) withContext(NonCancellable) { delay(delayMs) } else delay(delayMs)
            return value
        }

        override suspend fun artist(articleUrl: String?, mbid: String?) = answer("artist $articleUrl $mbid", artist)
        override suspend fun biography(artist: ArtistEntry) = answer("biography", bio)
        override suspend fun photo(artist: ArtistEntry) = answer("photo", photo)
    }

    private val found = FakeBios(entry, bio = Credited("b", credit), photo = Credited("https://photo", credit.copy(source = "Wikimedia Commons")))

    /** MusicBrainz' links for each id, and the ids it was asked about. */
    private class FakeMusicBrainz(val links: Map<String, String>) : MusicBrainzClient {
        val asked = ArrayList<String>()

        override suspend fun lookupUrlRels(mbid: String): JsonObject? {
            asked += mbid
            return links[mbid]?.let { Json.parseToJsonElement("""{"relations":[{"type":"official homepage","url":{"resource":"$it"}}]}""") as JsonObject }
        }

        override suspend fun searchRecordingsByIsrc(isrc: String): JsonObject? = null
        override suspend fun searchReleaseGroups(artist: String, album: String): JsonObject? = null
        override suspend fun browseReleases(releaseGroupId: String): JsonObject? = null
        override suspend fun releaseGroupUrlRels(releaseGroupId: String): JsonObject? = null
        override suspend fun releaseUrlRels(releaseId: String): JsonObject? = null
    }

    private fun page(wikipediaUrl: String? = "https://en.wikipedia.org/wiki/A") = ArtistProfile(
        id = "UC1", name = "A", avatarUrl = null, subscribersText = null,
        popular = listOf(TrackSummary("v", "Song", "A", null, 1.0, null)),
        albums = emptyList(), singles = emptyList(), related = emptyList(), wikipediaUrl = wikipediaUrl,
    )

    private fun enricher(
        bios: ArtistBioProvider,
        /** The library's artist, when the page shows a song of theirs. */
        mbid: String? = null,
        mb: MusicBrainzClient = FakeMusicBrainz(emptyMap()),
        visuals: SpotifyArtistVisuals? = null,
        visualsStall: Boolean = false,
    ): RealArtistAboutEnricher {
        val identities = mock<SongIdentities> {
            onBlocking { artistOnPage(eq("A"), eq(listOf("Song"))) } doReturn mbid
        }
        val spotify = mock<SpotifyApiClient> {
            if (visualsStall) {
                onBlocking { getArtistVisuals(any()) } doSuspendableAnswer { awaitCancellation() }
            } else {
                onBlocking { getArtistVisuals(any()) } doReturn visuals
            }
        }
        return RealArtistAboutEnricher(bios, identities, mb, spotify)
    }

    @Test fun `the bio, the links and the photo arrive with their credits`() = runTest {
        val about = enricher(found, mbid = "m1").enrich(page())!!
        assertThat(about.bio).isEqualTo("b")
        assertThat(about.bioCredit).isEqualTo(credit)
        assertThat(about.photoUrl).isEqualTo("https://photo")
        assertThat(about.photoCredit?.source).isEqualTo("Wikimedia Commons")
        assertThat(about.socials).containsExactly(instagram)
        // Who it is: the article the page links and the library's id, never the name.
        assertThat(found.asked.first()).isEqualTo("artist https://en.wikipedia.org/wiki/A m1")
    }

    @Test fun `MusicBrainz gives the links the encyclopedia doesn't have, by id`() = runTest {
        val mb = FakeMusicBrainz(mapOf("m1" to "https://a.com"))
        val without = FakeBios(entry.copy(links = emptyList()))
        assertThat(enricher(without, mb = mb).enrich(page())!!.socials).containsExactly(SocialLink("website", "https://a.com"))
        assertThat(enricher(FakeBios(artist = null), mbid = "m1", mb = mb).enrich(page())!!.socials).hasSize(1)
        // An artist nobody has placed isn't looked up by name, and one with links isn't asked about.
        assertThat(enricher(FakeBios(artist = null), mb = mb).enrich(page())).isNull()
        enricher(found, mbid = "m1", mb = mb).enrich(page())
        assertThat(mb.asked).containsExactly("m1", "m1")
    }

    @Test fun `with Spotify's photos no other photo is asked for`() = runTest {
        val about = enricher(found, visuals = SpotifyArtistVisuals(gallery = listOf("https://i/1", "https://i/2"), headerUrl = "https://i/h")).enrich(page())!!
        assertThat(about.gallery).containsExactly("https://i/1", "https://i/2").inOrder()
        assertThat(about.headerUrl).isEqualTo("https://i/h")
        assertThat(about.photoUrl).isNull()
        assertThat(found.asked).doesNotContain("photo")
    }

    @Test fun `Spotify's monthly listeners reach About, even when nothing else was found`() = runTest {
        val visuals = SpotifyArtistVisuals(gallery = emptyList(), headerUrl = null, monthlyListeners = 1_734_567L)
        val about = enricher(FakeBios(artist = null), visuals = visuals).enrich(page())!!
        assertThat(about.monthlyListeners).isEqualTo(1_734_567L)
        // The hero shows the count; About itself has nothing, so the section stays hidden.
        assertThat(about.hasSection).isFalse()
    }

    @Test fun `nothing found returns null`() = runTest {
        assertThat(enricher(FakeBios(artist = null)).enrich(page(wikipediaUrl = null))).isNull()
    }

    @Test fun `Spotify photos that never answer cost the photos, not the bio`() = runTest {
        val about = enricher(found, visualsStall = true).enrich(page())!!
        assertThat(about.bio).isEqualTo("b")
        assertThat(about.gallery).isEmpty()
        // Within the 4 s ArtistCache gives the whole enrich.
        assertThat(currentTime).isLessThan(4_000)
    }

    // Review on #770: a slow source overran ArtistCache's 4 s and the whole About went,
    // Spotify's listener count with it.

    private val spotifyCount = SpotifyArtistVisuals(
        gallery = emptyList(), headerUrl = null, monthlyListeners = 1_734_567L, topTrackTitles = listOf("Teen Age Riot"),
    )

    @Test fun `a slow source costs what it had left to say, never Spotify's count nor what is in`() = runTest {
        // Who it is at 1.5 s, the bio at 3 s, the photo too late.
        val slow = FakeBios(entry, bio = Credited("b", credit), photo = Credited("https://photo", credit), delayMs = 1_500L)
        val about = enricher(slow, visuals = spotifyCount).enrich(page())!!
        assertThat(about.monthlyListeners).isEqualTo(1_734_567L)
        assertThat(about.topTrackTitles).containsExactly("Teen Age Riot")
        assertThat(about.bio).isEqualTo("b")
        assertThat(about.photoUrl).isNull()
        assertThat(currentTime).isEqualTo(RealArtistAboutEnricher.TEXT_TIMEOUT_MS)
    }

    @Test fun `a call that can't be given up is not waited for`() = runTest {
        val about = enricher(FakeBios(entry, delayMs = 7_000L, blocks = true), visuals = spotifyCount).enrich(page())!!
        assertThat(about.monthlyListeners).isEqualTo(1_734_567L)
        assertThat(currentTime).isLessThan(4_000)
    }
}
