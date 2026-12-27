package com.stash.feature.library

import com.stash.core.ui.util.uiText
import com.stash.core.ui.util.writtenText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * An empty Library tab names the search or filter that emptied it; it used to say "Sync your
 * library to see tracks here" under a forgotten FLAC filter or a search that matched nothing.
 */
class LibraryEmptyCopyTest {

    @Test fun `no search and no filter keeps the tab's own empty line`() {
        assertNull(noMatchMessage(R.string.library_none_songs, query = "  ", filter = SourceFilter.ALL))
    }

    @Test fun `a filter alone is named`() {
        assertEquals(
            uiText(R.string.library_none_filter, writtenText("FLAC")),
            noMatchMessage(R.string.library_none_songs, "", SourceFilter.FLAC),
        )
    }

    @Test fun `a search alone is quoted`() {
        assertEquals(
            uiText(R.string.library_none_artists, "beatles"),
            noMatchMessage(R.string.library_none_artists, " beatles "),
        )
    }

    @Test fun `search and filter together`() {
        assertEquals(
            uiText(R.string.library_none_filter_match, uiText(R.string.library_filter_non_flac), "beatles"),
            noMatchMessage(R.string.library_none_songs, "beatles", SourceFilter.NON_FLAC),
        )
    }

    @Test fun `only a real filter has a label`() {
        assertNull(sourceFilterLabel(SourceFilter.ALL))
        assertEquals(writtenText("YouTube"), sourceFilterLabel(SourceFilter.YOUTUBE))
    }

    // ── The not-downloaded filter (was "Online" until the mode took that name) ──

    @Test fun `the not-downloaded filter is never called Online, which is the mode's name`() {
        assertEquals(uiText(R.string.library_filter_not_downloaded), sourceFilterLabel(SourceFilter.ONLINE))
        // The words are resources: read them from the module's strings.xml (tests run in the module's folder).
        for (folder in listOf("values", "values-es")) {
            val filters = Regex("<string name=\"library_filter_\\w+\">(.*?)</string>")
                .findAll(java.io.File("src/main/res/$folder/strings.xml").readText())
                .map { it.groupValues[1] }.toList()
            assertEquals(false, filters.isEmpty())
            assertEquals(emptyList<String>(), filters.filter { it in setOf("Online", "Offline", "En línea", "Sin conexión") })
        }
    }

    @Test fun `its chip and empty lines read as plain phrases`() {
        assertEquals(uiText(R.string.library_showing_not_downloaded), activeFilterChipLabel(SourceFilter.ONLINE))
        assertEquals(
            uiText(R.string.library_none_not_downloaded),
            noMatchMessage(R.string.library_none_songs, "", SourceFilter.ONLINE),
        )
        assertEquals(
            uiText(R.string.library_none_not_downloaded_match, "beatles"),
            noMatchMessage(R.string.library_none_songs, " beatles ", SourceFilter.ONLINE),
        )
    }

    @Test fun `every other filter's chip names it`() {
        assertNull(activeFilterChipLabel(SourceFilter.ALL))
        assertEquals(uiText(R.string.library_showing_only, writtenText("FLAC")), activeFilterChipLabel(SourceFilter.FLAC))
        assertEquals(
            uiText(R.string.library_showing_only, uiText(R.string.library_filter_downloaded)),
            activeFilterChipLabel(SourceFilter.DOWNLOADED),
        )
    }

    // ── A library with nothing downloaded ─────────────────────────────

    @Test fun `with a service connected the empty library leads with Sync`() {
        val prompt = emptyLibraryPrompt(anyServiceConnected = true)
        assertEquals(false, prompt.connectFirst)
        assertEquals(R.string.library_empty_sync, prompt.primaryLabel)
    }

    @Test fun `with nothing connected it leads with connecting a service`() {
        val prompt = emptyLibraryPrompt(anyServiceConnected = false)
        assertEquals(true, prompt.connectFirst)
        assertEquals(R.string.library_empty_connect, prompt.primaryLabel)
    }

    @Test fun `either way it names Search and importing from the phone`() {
        // The words are resources now: read them from the module's strings.xml (tests run in the module's folder).
        val xml = java.io.File("src/main/res/values/strings.xml").readText()
        val names = mapOf(
            R.string.library_empty_body_connected to "library_empty_body_connected",
            R.string.library_empty_body_not_connected to "library_empty_body_not_connected",
        )
        for (connected in listOf(true, false)) {
            val name = names.getValue(emptyLibraryPrompt(connected).body)
            val body = Regex("<string name=\"$name\">(.*?)</string>").find(xml)!!.groupValues[1]
            assertEquals(true, "Search" in body)
            assertEquals(true, "import audio files from this phone" in body)
        }
    }
}
