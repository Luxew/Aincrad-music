package com.stash.core.data.bio

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.source.NO_CACHE
import com.stash.core.data.source.TEST_USER_AGENT
import com.stash.core.data.source.TestVersion
import com.stash.core.data.source.openGate
import com.stash.data.ytmusic.model.SocialLink
import com.stash.data.ytmusic.model.SourceCredit
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/** Who an artist is, asked of a local server that answers as Wikidata, Wikipedia and Commons did on 2026-12-25. */
class WikimediaBiosTest {

    private val server = MockWebServer()
    private val asked = CopyOnWriteArrayList<RecordedRequest>()
    private lateinit var bios: WikimediaBios

    @Before fun setUp() {
        server.start()
        bios = WikimediaBios(OkHttpClient(), TestVersion, NO_CACHE).apply {
            api = { host -> server.url("/$host") }
            gate = openGate()
            languages = { listOf("es", "en") }
            clock = { NOW }
        }
    }

    @After fun tearDown() = server.shutdown()

    /** Answers each question with what [reply] gives for its site, or 500 when it gives nothing. */
    private fun answering(reply: (host: String, url: HttpUrl) -> String?) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request
                val url = request.requestUrl!!
                return reply(url.pathSegments.first(), url)?.let { MockResponse().setBody(it) } ?: MockResponse().setResponseCode(500)
            }
        }
    }

    private fun HttpUrl.of(name: String) = queryParameter(name)

    private fun hits(vararg ids: String) = """{"query":{"search":[${ids.joinToString(",") { """{"title":"$it"}""" }}]}}"""

    private fun claim(value: String, rank: String = "normal", ended: Boolean = false) =
        """{"rank":"$rank","mainsnak":{"datavalue":{"value":"$value"}}${if (ended) ""","qualifiers":{"P582":[{}]}""" else ""}}"""

    private fun entity(id: String, claims: Map<String, List<String>> = emptyMap(), articles: Map<String, String> = emptyMap()): String {
        val said = claims.entries.joinToString(",") { (property, values) -> """"$property":[${values.joinToString(",")}]""" }
        val links = articles.entries.joinToString(",") { (site, title) -> """"$site":{"title":"$title"}""" }
        return """{"entities":{"$id":{"id":"$id","claims":{$said},"sitelinks":{$links}}}}"""
    }

    private fun article(extract: String, url: String) = """{"query":{"pages":[{"extract":"$extract","fullurl":"$url"}]}}"""

    private val nirvana = entity(
        "Q11649",
        claims = mapOf("P434" to listOf(claim(US)), "P18" to listOf(claim("Nirvana around 1992.jpg")), "P2003" to listOf(claim("nirvana"))),
        articles = mapOf("eswiki" to "Nirvana (banda)", "enwiki" to "Nirvana (band)"),
    )

    @Test fun `a MusicBrainz id leads to the article in the reader's language, with its credit`() = runTest {
        answering { host, url ->
            when {
                url.of("list") == "search" -> hits("Q11649").takeIf { url.of("srsearch") == "haswbstatement:P434=$US" }
                host == "www.wikidata.org" -> nirvana.takeIf { url.of("ids") == "Q11649" && url.of("sitefilter") == "eswiki|enwiki" }
                else -> article("Nirvana ( ) fue  una banda.\\n\\nSe formó en Aberdeen.\u200B", "https://es.wikipedia.org/wiki/Nirvana_(banda)")
                    .takeIf { host == "es.wikipedia.org" && url.of("titles") == "Nirvana (banda)" }
            }
        }

        val artist = bios.artist(articleUrl = null, mbid = US)!!
        val bio = bios.biography(artist)!!

        assertThat(artist.links).containsExactly(SocialLink("instagram", "https://www.instagram.com/nirvana/"))
        assertThat(bio.value).isEqualTo("Nirvana fue una banda.\n\nSe formó en Aberdeen.")
        assertThat(bio.credit).isEqualTo(
            SourceCredit(
                source = "Wikipedia", url = "https://es.wikipedia.org/wiki/Nirvana_(banda)",
                license = "CC BY-SA 4.0", licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
                language = "es", entityId = "Q11649", confidence = 100, readAt = NOW,
            ),
        )
    }

    @Test fun `every question says who asks and how long the answer may be kept`() = runTest {
        answering { _, _ -> hits() }
        bios.artist(articleUrl = null, mbid = US)
        assertThat(asked.single().getHeader("User-Agent")).isEqualTo(TEST_USER_AGENT)
        assertThat(asked.single().requestUrl!!.of("maxage")).isEqualTo("604800")
    }

    @Test fun `the article YouTube links is followed to its artist, even from an old address`() = runTest {
        answering { host, url ->
            when {
                host == "en.wikipedia.org" -> """{"query":{"pages":[{"pageprops":{"wikibase_item":"Q219237"}}]}}"""
                    .takeIf { url.of("titles") == "Rick Astley" && url.of("redirects") == "1" }
                else -> entity("Q219237", articles = mapOf("enwiki" to "Rick Astley")).takeIf { url.of("ids") == "Q219237" }
            }
        }

        val artist = bios.artist("https://en.wikipedia.org/wiki/Rick_Astley", mbid = null)!!

        assertThat(artist.entityId).isEqualTo("Q219237")
        assertThat(artist.articles).containsExactly("en", "Rick Astley")
        assertThat(artist.confidence).isLessThan(100)
    }

    @Test fun `an article about another artist than the library's is not taken`() = runTest {
        answering { host, url ->
            when {
                url.of("list") == "search" -> hits() // Wikidata doesn't know the library's
                host == "en.wikipedia.org" -> """{"query":{"pages":[{"pageprops":{"wikibase_item":"Q11649"}}]}}"""
                else -> nirvana
            }
        }
        val link = "https://en.wikipedia.org/wiki/Nirvana_(band)"

        assertThat(bios.artist(link, mbid = UK)).isNull()
        assertThat(bios.artist(link, mbid = US)?.entityId).isEqualTo("Q11649")
    }

    @Test fun `an id that two entities have names neither`() = runTest {
        answering { _, url -> if (url.of("list") == "search") hits("Q1", "Q2") else nirvana }
        assertThat(bios.artist(articleUrl = null, mbid = US)).isNull()
        assertThat(asked).hasSize(1)
    }

    @Test fun `their pages leave out what no longer holds and what isn't an address`() = runTest {
        answering { _, url ->
            if (url.of("list") == "search") hits("Q1") else entity(
                "Q1",
                claims = mapOf(
                    "P856" to listOf(claim("https://given-up.example", ended = true), claim("https://second.example"), claim("https://first.example", rank = "preferred")),
                    "P2002" to listOf(claim("wrong", rank = "deprecated"), claim("right")),
                    "P2003" to listOf(claim("not a/handle")),
                    "P3283" to listOf(claim("band")),
                ),
            )
        }

        assertThat(bios.artist(articleUrl = null, mbid = US)!!.links).containsExactly(
            SocialLink("website", "https://first.example"),
            SocialLink("x", "https://x.com/right"),
            SocialLink("bandcamp", "https://band.bandcamp.com/"),
        ).inOrder()
    }

    @Test fun `without an article in the reader's language the next one is read`() = runTest {
        answering { host, _ -> article("Nirvana was a band.", "https://en.wikipedia.org/wiki/Nirvana_(band)").takeIf { host == "en.wikipedia.org" } }
        val bio = bios.biography(ArtistEntry("Q1", articles = mapOf("en" to "Nirvana (band)"), confidence = 100))!!
        assertThat(bio.value).isEqualTo("Nirvana was a band.")
        assertThat(bio.credit.language).isEqualTo("en")
    }

    private fun picture(artist: String?, license: String?) = """{"query":{"pages":[{"imageinfo":[{
        "thumburl":"https://upload.example/960px-a.jpg?utm_source=x","descriptionurl":"https://commons.example/File:A.jpg",
        "extmetadata":{${listOfNotNull(
        artist?.let { """"Artist":{"value":"$it"}""" },
        license?.let { """"LicenseShortName":{"value":"$it"},"LicenseUrl":{"value":"https://license.example"}""" },
    ).joinToString(",")}}}]}]}}"""

    private val withPhoto = ArtistEntry("Q1", photoFile = "A.jpg", confidence = 90)

    @Test fun `a photo comes with who took it and under what licence`() = runTest {
        answering { host, url ->
            picture("""<a href='//x'>P.B. Rage</a> &amp; Co""", "CC BY-SA 2.0").takeIf { host == "commons.wikimedia.org" && url.of("titles") == "File:A.jpg" }
        }
        val photo = bios.photo(withPhoto)!!
        assertThat(photo.value).isEqualTo("https://upload.example/960px-a.jpg")
        assertThat(photo.credit).isEqualTo(
            SourceCredit(
                source = "Wikimedia Commons", url = "https://commons.example/File:A.jpg", license = "CC BY-SA 2.0",
                licenseUrl = "https://license.example", author = "P.B. Rage & Co", entityId = "Q1", confidence = 90, readAt = NOW,
            ),
        )
    }

    @Test fun `a photo that can't be credited isn't shown`() = runTest {
        answering { _, _ -> picture(artist = null, license = "CC BY-SA 2.0") }
        assertThat(bios.photo(withPhoto)).isNull()
        answering { _, _ -> picture(artist = "Someone", license = null) }
        assertThat(bios.photo(withPhoto)).isNull()
        answering { _, _ -> picture(artist = null, license = "Public domain") }
        assertThat(bios.photo(withPhoto)!!.credit.author).isNull()
        // A logo or a scan in another format isn't a photo of them.
        asked.clear()
        assertThat(bios.photo(withPhoto.copy(photoFile = "Logo.svg"))).isNull()
        assertThat(asked).isEmpty()
    }

    @Test fun `a site that fails or says something else is no answer`() = runTest {
        answering { _, _ -> null }
        assertThat(bios.artist("https://en.wikipedia.org/wiki/X", US)).isNull()
        answering { _, _ -> "You are making too many requests" }
        assertThat(bios.artist("https://en.wikipedia.org/wiki/X", US)).isNull()
        assertThat(bios.biography(ArtistEntry("Q1", articles = mapOf("es" to "X"), confidence = 100))).isNull()
        assertThat(bios.photo(withPhoto)).isNull()
    }

    @Test fun `an article's address says its Wikipedia and its title`() {
        assertThat(WikimediaBios.articleAt("https://en.wikipedia.org/wiki/Nirvana_(band)")).isEqualTo("en.wikipedia.org" to "Nirvana (band)")
        assertThat(WikimediaBios.articleAt("https://es.m.wikipedia.org/wiki/Bj%C3%B6rk?x=1#y")).isEqualTo("es.wikipedia.org" to "Björk")
        assertThat(WikimediaBios.articleAt("https://en.wikipedia.org/wiki/AC/DC")).isEqualTo("en.wikipedia.org" to "AC/DC")
        assertThat(WikimediaBios.articleAt("https://example.org/wiki/Nirvana")).isNull()
        assertThat(WikimediaBios.articleAt("https://en.wikipedia.org.evil.example/wiki/Nirvana")).isNull()
    }

    @Test fun `the phone's language goes first, then English and Spanish`() {
        assertThat(WikimediaBios.languagesFor(Locale.forLanguageTag("es-ES"))).containsExactly("es", "en").inOrder()
        assertThat(WikimediaBios.languagesFor(Locale.forLanguageTag("he-IL"))).containsExactly("he", "en", "es").inOrder()
        assertThat(WikimediaBios.languagesFor(Locale.ROOT)).containsExactly("en", "es").inOrder()
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
        const val US = "5b11f4ce-a62d-471e-81fc-a69a8278c7da"
        const val UK = "9282c8b4-ca0b-4c6b-b7e3-4f7762dfc4d6"
    }
}
