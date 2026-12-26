package com.stash.core.data.bio

import com.stash.core.common.AppVersionProvider
import com.stash.core.common.catalogueUserAgent
import com.stash.core.common.source.SourceGate
import com.stash.core.data.identity.RecordingMatching
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceCache
import com.stash.core.data.source.SourceFreshness
import com.stash.core.data.source.SourceHttp
import com.stash.core.data.source.SourceReply
import com.stash.core.data.source.SourceSwitches
import com.stash.data.ytmusic.model.SocialLink
import com.stash.data.ytmusic.model.SourceCredit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Biographies from Wikipedia, their links from Wikidata and their photos from Wikimedia Commons.
 *
 * - Wikidata says who is who: it knows the article of each artist and their MusicBrainz id. Its data is CC0.
 * - Wikipedia's text is under CC BY-SA 4.0 and each photo of Commons under its own licence: both are shown with their
 *   source, a link to it and the licence ([SourceCredit]).
 * - Their rules (read 2026-12-25): 200 requests a minute for an app that says how to reach its authors, one after the
 *   other, and a `Retry-After` to respect. [SourceGate] sees to it. Only public ids and titles are sent.
 */
@Singleton
class WikimediaBios @Inject constructor(
    okHttpClient: OkHttpClient,
    appVersion: AppVersionProvider,
    cache: SourceCache,
    private val switches: SourceSwitches = SourceSwitches.AllOn,
) : ArtistBioProvider {
    private val json = Json { ignoreUnknownKeys = true }

    /** Test seams: each site's address, the pace, the languages in order of preference, and the clock. */
    internal var api: (host: String) -> HttpUrl = { "https://$it/w/api.php".toHttpUrl() }
    internal var gate = SourceGate("Wikimedia", MIN_INTERVAL_MS)
    internal var languages: () -> List<String> = { languagesFor(Locale.getDefault()) }
    internal var clock: () -> Long = System::currentTimeMillis

    private val http by lazy {
        SourceHttp(okHttpClient, appVersion.catalogueUserAgent(), gate, cache.cache, KEPT) { switches.on(OutsideSource.WIKIPEDIA) }
    }

    override suspend fun artist(articleUrl: String?, mbid: String?): ArtistEntry? {
        if (mbid != null) {
            entityWith(mbid)?.let { id -> entry(id, RecordingMatching.SURE) }?.let { return it }
        }
        val linked = articleUrl?.let { entityOf(it) }?.let { entry(it, RecordingMatching.STRONG) } ?: return null
        // The library and the article are about two artists of one name: neither is taken.
        return linked.takeIf { mbid == null || it.mbids.isEmpty() || mbid in it.mbids }
    }

    /** The one entity that has this MusicBrainz id. */
    private suspend fun entityWith(mbid: String): String? =
        ask(WIKIDATA, "action" to "query", "list" to "search", "srprop" to "", "srlimit" to "2", "srsearch" to "haswbstatement:$MUSICBRAINZ_ID=$mbid")
            .at("query", "search").list().singleOrNull().at("title").text()

    /** The entity an article is about. Asked of its Wikipedia, which follows an article that has moved. */
    private suspend fun entityOf(articleUrl: String): String? {
        val (host, title) = articleAt(articleUrl) ?: return null
        return ask(host, "action" to "query", "prop" to "pageprops", "ppprop" to "wikibase_item", "redirects" to "1", "titles" to title)
            .at("query", "pages").list().firstOrNull().at("pageprops", "wikibase_item").text()
    }

    private suspend fun entry(id: String, confidence: Int): ArtistEntry? {
        val sites = languages().joinToString("|") { "${it}wiki" }
        val answer = ask(WIKIDATA, "action" to "wbgetentities", "ids" to id, "props" to "claims|sitelinks", "sitefilter" to sites)
        // Under its new id when two were merged, so not looked up by [id].
        val entity = (answer.at("entities") as? JsonObject)?.values?.firstOrNull() as? JsonObject ?: return null
        val links = (entity["sitelinks"] as? JsonObject).orEmpty()
        return ArtistEntry(
            entityId = entity.at("id").text() ?: id,
            mbids = values(entity, MUSICBRAINZ_ID),
            articles = links.mapNotNull { (site, link) -> link.at("title").text()?.let { site.removeSuffix("wiki") to it } }.toMap(),
            links = PAGES.mapNotNull { page -> values(entity, page.property).firstNotNullOfOrNull(page::link) },
            photoFile = values(entity, PHOTO).firstOrNull(),
            confidence = confidence,
        )
    }

    /** What the entity says of [property], the preferred first. Without what no longer holds: a website given up may be anyone's now. */
    private fun values(entity: JsonObject, property: String): List<String> =
        entity.at("claims", property).list()
            .filter { it.at("rank").text() != "deprecated" && it.at("qualifiers", UNTIL) == null }
            .sortedByDescending { it.at("rank").text() == "preferred" }
            .mapNotNull { it.at("mainsnak", "datavalue", "value").text() }

    override suspend fun biography(artist: ArtistEntry): Credited? {
        for (language in languages()) {
            val title = artist.articles[language] ?: continue
            val page = ask(
                "$language.wikipedia.org", "action" to "query", "prop" to "extracts|info", "exintro" to "1",
                "explaintext" to "1", "inprop" to "url", "redirects" to "1", "titles" to title,
            ).at("query", "pages").list().firstOrNull()
            val text = page.at("extract").text()?.let(::tidy)?.takeIf { it.isNotEmpty() } ?: continue
            val credit = SourceCredit(
                source = WIKIPEDIA,
                url = page.at("fullurl").text() ?: continue,
                license = TEXT_LICENSE,
                licenseUrl = TEXT_LICENSE_URL,
                language = language,
                entityId = artist.entityId,
                confidence = artist.confidence,
                readAt = clock(),
            )
            return Credited(text, credit)
        }
        return null
    }

    override suspend fun photo(artist: ArtistEntry): Credited? {
        val file = artist.photoFile?.takeIf { it.substringAfterLast('.').lowercase() in PICTURES } ?: return null
        val info = ask(
            COMMONS, "action" to "query", "prop" to "imageinfo", "iiprop" to "url|extmetadata", "iiurlwidth" to PHOTO_WIDTH,
            "iiextmetadatafilter" to "Artist|LicenseShortName|LicenseUrl", "titles" to "File:$file",
        ).at("query", "pages").list().firstOrNull().at("imageinfo").list().firstOrNull()
        fun said(name: String) = info.at("extmetadata", name, "value").text()

        val license = said("LicenseShortName") ?: return null
        val author = said("Artist")?.let(::plain)?.takeIf { it.isNotEmpty() }
        // Whoever took it has to be named, unless they gave the photo away.
        if (author == null && FREE_OF_CREDIT.none { license.startsWith(it, ignoreCase = true) }) return null
        val url = info.at("thumburl").text() ?: info.at("url").text() ?: return null
        val credit = SourceCredit(
            source = WIKIMEDIA_COMMONS,
            url = info.at("descriptionurl").text() ?: return null,
            license = license,
            licenseUrl = said("LicenseUrl"),
            author = author,
            entityId = artist.entityId,
            confidence = artist.confidence,
            readAt = clock(),
        )
        return Credited(url.substringBefore('?'), credit)
    }

    /** One question to a Wikimedia site; null when it didn't answer. They send no time to keep an answer unless asked to. */
    private suspend fun ask(host: String, vararg question: Pair<String, String>): JsonObject? {
        val url = api(host).newBuilder().apply {
            question.forEach { (name, value) -> addQueryParameter(name, value) }
            addQueryParameter("format", "json")
            addQueryParameter("formatversion", "2")
            addQueryParameter("maxage", KEPT.foundS.toString())
            addQueryParameter("smaxage", KEPT.foundS.toString())
        }.build()
        return (http.get(url.toString(), TIMEOUT_MS) as? SourceReply.Answer)?.takeIf { it.ok }
            ?.let { runCatching { json.parseToJsonElement(it.body).jsonObject }.getOrNull() }
    }

    /** A page of the artist's own on another site: how Wikidata files it, and its address. */
    private class Page(val property: String, private val kind: String, private val address: String) {
        fun link(value: String): SocialLink? = when {
            address.isEmpty() -> value.toHttpUrlOrNull()?.let { SocialLink(kind, value) }
            HANDLE.matches(value) -> SocialLink(kind, address.replace("$", value))
            else -> null
        }
    }

    internal companion object {
        const val WIKIPEDIA = "Wikipedia"
        const val WIKIMEDIA_COMMONS = "Wikimedia Commons"
        private const val WIKIDATA = "www.wikidata.org"
        private const val COMMONS = "commons.wikimedia.org"

        /** What Wikipedia's text is under, as its pages say at the foot. */
        const val TEXT_LICENSE = "CC BY-SA 4.0"
        const val TEXT_LICENSE_URL = "https://creativecommons.org/licenses/by-sa/4.0/"

        /** Wikidata's names for what is read of an artist. */
        private const val MUSICBRAINZ_ID = "P434"
        private const val PHOTO = "P18"
        private const val UNTIL = "P582"
        private val PAGES = listOf(
            Page("P856", "website", ""),
            Page("P2003", "instagram", "https://www.instagram.com/$/"),
            Page("P2002", "x", "https://x.com/$"),
            Page("P7085", "tiktok", "https://www.tiktok.com/@$"),
            Page("P2397", "youtube", "https://www.youtube.com/channel/$"),
            Page("P2013", "facebook", "https://www.facebook.com/$"),
            Page("P3040", "soundcloud", "https://soundcloud.com/$"),
            Page("P3283", "bandcamp", "https://$.bandcamp.com/"),
        )
        private val HANDLE = Regex("[A-Za-z0-9._-]+")

        private val PICTURES = setOf("jpg", "jpeg", "png", "webp")
        private val FREE_OF_CREDIT = listOf("CC0", "Public domain", "PD")

        /** One of the widths Commons keeps ready. */
        private const val PHOTO_WIDTH = "960"

        /** 200 a minute is the limit. */
        private const val MIN_INTERVAL_MS = 300L

        /** They answer in 0.1 to 0.8 s (measured 2026-12-25); the artist page doesn't wait longer than this for all of it. */
        private const val TIMEOUT_MS = 3_000L
        private val KEPT = SourceFreshness(foundS = 7L * 24 * 3_600, missingS = 24L * 3_600)

        private val ARTICLE = Regex("""^https?://([a-z-]+)(?:\.m)?\.wikipedia\.org/wiki/[^/?#]+""")

        /** The Wikipedia and the title in an article's address, or null when it isn't one. */
        fun articleAt(url: String): Pair<String, String>? {
            val language = ARTICLE.find(url)?.groupValues?.get(1) ?: return null
            val title = url.toHttpUrlOrNull()?.pathSegments?.drop(1)?.joinToString("/")?.replace('_', ' ')?.trim()
            return title?.takeIf { it.isNotEmpty() }?.let { "$language.wikipedia.org" to it }
        }

        /** The phone's language (the app's own, from Android 13), then English and Spanish. */
        fun languagesFor(locale: Locale): List<String> {
            // The tag, not `language`, which still says "iw" for Hebrew and "in" for Indonesian.
            val own = when (val tag = locale.toLanguageTag().substringBefore('-')) {
                "nb" -> "no"
                "und" -> null
                else -> tag
            }
            return listOfNotNull(own, "en", "es").distinct()
        }

        /** An article's opening without what its templates leave behind: empty brackets, double spaces, invisible marks. */
        fun tidy(extract: String): String = extract
            .replace("\u200B", "")
            .replace(Regex("""\s*\([\s,;:]*\)"""), "")
            .lines()
            .map { it.replace(Regex("""[ \u00A0]+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

        /** A name out of the HTML that Commons gives it in. */
        fun plain(html: String): String = html
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ").replace("&#160;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&#039;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}

private fun JsonElement?.at(vararg path: String): JsonElement? = path.fold(this) { at, name -> (at as? JsonObject)?.get(name) }

private fun JsonElement?.list(): List<JsonElement> = (this as? JsonArray).orEmpty()

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
