package com.stash.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screens already in Spanish stay in Spanish: every text of theirs has its translation, and none is written in the code,
 * where it is English on every phone.
 *
 * Reads the sources and the resource files themselves, as [TalkBackTextTest] does for what is only spoken.
 */
class SpanishTextTest {

    @Test fun `every text has its Spanish`() {
        for ((module, leaving) in SCREENS) {
            val spanish = spanish(module)
            val missing = english(module).keys.filter { name -> leaving.none(name::startsWith) && spanish[name].isNullOrBlank() }
            assertEquals("$module has these in English only", emptyList<String>(), missing)
        }
    }

    @Test fun `the Spanish has the same placeholders, and no text of its own`() {
        for (module in SCREENS.keys) {
            val english = english(module)
            for ((name, text) in spanish(module)) {
                val original = english[name]
                assertTrue("$module: $name is only in Spanish", original != null)
                assertEquals("$module: $name", SourceTexts.placeholders(original!!), SourceTexts.placeholders(text))
            }
        }
    }

    @Test fun `a Spanish plural has the form for a million too`() {
        for (module in SCREENS.keys) {
            val english = english(module)
            for ((name, text) in spanish(module)) {
                if (SourceTexts.quantities(english[name].orEmpty()).isEmpty()) continue
                assertEquals("$module: $name", setOf("one", "many", "other"), SourceTexts.quantities(text))
            }
        }
    }

    @Test fun `no visible text is written in the code`() {
        for (module in SCREENS.keys) {
            val sources = SourceTexts.kotlinSources(module)
            assertTrue("$module was read", sources.size > 20)
            val written = sources
                .filter { file -> LEAVING.none { it in file.invariantSeparatorsPath } }
                .flatMap { file -> visibleLiterals(file.readText()).map { "${file.name}: $it" } }
                .filterNot { it.substringAfter(": ") in AS_WRITTEN || it in LISTEN_TOGETHER || it in LIBRARY || it in COMMON }
            assertEquals("give these a string resource and its Spanish", emptyList<String>(), written)
        }
    }

    @Test fun `the scan sees a text in every shape the code uses`() {
        val code = """
            Text("Queue", style = style)
            title = { Text("Adjust sync") },
            Text(if (saving) "Saving…" else "Save with song file")
            text = "Playing from ${'$'}source",
            SheetOptionRow(icon = icon, label = "Cancel timer", onClick = onCancel)
            Toast.makeText(context, "Downloaded", Toast.LENGTH_SHORT)
            _userMessages.tryEmit("Playing next")
            NowPlayingAction.QUEUE -> "Queue it"
            track?.title ?: "Not Playing"
            placeholder: String = "Filter tracks...",
            // Text("a comment")
            animateFloatAsState(1f, label = "artCycle")
            text = "${'$'}title · ${'$'}artist"
            Text(stringResource(R.string.np_done))
        """.trimIndent()
        assertEquals(
            listOf(
                "Queue", "Adjust sync", "Saving…", "Save with song file", "Playing from ${'$'}source", "Cancel timer", "Downloaded",
                "Playing next", "Queue it", "Not Playing", "Filter tracks...",
            ),
            visibleLiterals(code),
        )
    }

    private fun english(module: String) = SourceTexts.texts(module) { it == "values" }

    private fun spanish(module: String) = SourceTexts.texts(module) { it.startsWith("values-es") }

    /** The texts [code] shows. An animation's label is one word in lower case ("artCycle"), so it isn't one. */
    private fun visibleLiterals(code: String): List<String> = SourceTexts.literals(code, VISIBLE_LITERAL).filter { literal ->
        val words = SourceTexts.written(literal).trim()
        WORD.containsMatchIn(words) && (words.first { it.isLetter() }.isUpperCase() || ' ' in words)
    }

    private companion object {
        /** The modules in Spanish, and the prefixes of what they keep in English: docs/BORRADO_FASE_5.md deletes it. */
        val SCREENS = mapOf(
            "feature/nowplaying" to listOf(
                "listen_", "go_live_", "room_", "life_", "phrase_", "activity_", "recap_", "session_ended_plain", "decks_", "dj_",
                "song_card_artist", "mini_session_", "play_on_remote_play_here",
            ),
            "feature/library" to emptyList<String>(),
            "core/ui" to emptyList<String>(),
        )

        /** Those same screens' files. */
        val LEAVING = listOf(
            "feature/library/madeforyou/",
            "feature/library/share/SharedMix",
            "feature/library/share/ShareMix",
            "feature/nowplaying/handoff/",
            "feature/nowplaying/listen/",
            "feature/nowplaying/remote/",
        )

        /** What Listen together still says from a screen that stays. */
        val LISTEN_TOGETHER = listOf(
            "End the session for everyone?",
            "The person listening with you will be dropped.",
            "The ${'$'}others people listening with you will be dropped.",
            "End",
            "Cancel",
            "Someone",
            "Leave the session?",
            "${'$'}nextHost will host, and the music keeps playing for everyone else.",
            "Leave",
        ).map { "NowPlayingScreen.kt: $it" }

        /** In Library: the way into Stash Bot, which leaves too, and a name in the play history that no screen shows. */
        val LIBRARY = listOf("MixBuilderScreen.kt: Ask Stash Bot", "LikedSongsDetailViewModel.kt: ALL")

        /** In core:ui: the way into Community, which leaves too, and the songs of two design previews. */
        val COMMON = listOf(
            "TrackOptionsSheet.kt: Post to Community", "DetailTrackRow.kt: Glory Box", "TrackListItem.kt: Wandering Star",
        )

        /** Names, the words of the Link Start sequence, and the credit lines their services ask for word by word. */
        val AS_WRITTEN = setOf(
            "Bit-perfect", "Hi-Res", "FLAC", "Spotify", "YouTube", "SoundCloud",
            "LINK START", "AINCRAD MUSIC", "WELCOME TO AINCRAD MUSIC",
            "Data provided by Discogs", "Lyrics by ${'$'}{attribution.provider}",
        )

        /** A quoted text where the app shows one: a Text, a named text or its default, a message, or the branch of an if, when or elvis. */
        val VISIBLE_LITERAL = Regex(
            """(?:\bText\(\s*|\b(?:text|label|title|subtitle|action|actionLabel|message|placeholder|dismissDescription)(?::\s*String)?\s*=\s*""" +
                """|\bappend\(\s*|\bmakeText\(\s*[\w.]+,\s*|\b(?:tryEmit|emit|showSnackbar)\(\s*|->\s*|\belse\s+|\?:\s*|\breturn\s+)""" +
                """(?:text\s*=\s*)?(?:if\s*\(.*?\)\s*)?"((?:[^"\\]|\\.)*)"""",
        )
        val WORD = Regex("""\p{L}{2,}""")
    }
}
