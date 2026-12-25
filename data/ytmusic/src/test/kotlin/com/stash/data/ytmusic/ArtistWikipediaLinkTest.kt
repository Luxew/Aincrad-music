package com.stash.data.ytmusic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which Wikipedia article an artist page's description names, as YouTube writes it (Rick Astley's). */
class ArtistWikipediaLinkTest {

    private fun header(vararg runs: String): JsonObject =
        Json.parseToJsonElement("""{"description":{"runs":[${runs.joinToString(",")}]}}""").jsonObject

    private fun text(said: String) = """{"text":"$said"}"""

    private fun link(said: String, url: String) = """{"text":"$said","navigationEndpoint":{"urlEndpoint":{"url":"$url"}}}"""

    @Test fun `the article is read whole from its link, not from the shortened text`() {
        val h = header(
            text("Richard Paul Astley is an English singer. From Wikipedia ("),
            link("https://en.wikipedia.org/wiki/Rick_As...", "https://en.wikipedia.org/wiki/Rick_Astley"),
            text(") under Creative Commons Attribution CC-BY-SA 3.0 ("),
            link("http://creativecommons.org/licenses/b...", "http://creativecommons.org/licenses/by-sa/3.0/legalcode"),
        )
        assertEquals("https://en.wikipedia.org/wiki/Rick_Astley", parseWikipediaUrl(h))
    }

    @Test fun `a description the artist wrote names none`() {
        assertNull(parseWikipediaUrl(header(text("Our new album is out. More on https://en.wikipedia.org/wiki/Us"))))
        assertNull(parseWikipediaUrl(header(link("our site", "https://example.com/?from=https://en.wikipedia.org/wiki/Us"))))
        assertNull(parseWikipediaUrl(Json.parseToJsonElement("{}").jsonObject))
    }
}
