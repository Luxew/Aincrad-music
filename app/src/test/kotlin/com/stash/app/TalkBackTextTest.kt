package com.stash.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What TalkBack reads lives in the string files, with its Spanish. Written in the code it stays English on every phone,
 * and nobody sees it on screen to notice.
 *
 * Reads the sources and the resource files themselves, as [AincradIdentityTest] does.
 */
class TalkBackTextTest {

    @Test fun `no spoken text is written in the code`() {
        val sources = MODULE_ROOTS.flatMap(SourceTexts::kotlinSources)
        assertTrue("the sources were read", sources.size > 1_000)
        val written = sources
            .filter { file -> LEAVING.none { it in file.invariantSeparatorsPath } }
            .flatMap { file -> spokenLiterals(file.readText()).map { "${file.name}: $it" } }
            .filterNot { it.substringAfter(": ") in STASH_ONLY }
        assertEquals("give these a string resource and its Spanish", emptyList<String>(), written)
    }

    @Test fun `the scan sees a text in every shape the code uses`() {
        val code = """
            Icon(icon, contentDescription = "Back")
            contentDescription = if (playing) "Pause" else "Play",
            contentDescription = "Play ${'$'}title"
            stateDescription = "On"
            CustomAccessibilityAction("Move up") { true }
            semantics { onClick(label = "Put it back") { true } }
            // contentDescription = "a comment"
            contentDescription = "${'$'}title. ${'$'}{body.trim()}"
            contentDescription = stringResource(R.string.cd_back)
        """.trimIndent()
        assertEquals(listOf("Back", "Pause", "Play ${'$'}title", "On", "Move up", "Put it back"), spokenLiterals(code))
    }

    @Test fun `every spoken text has its Spanish, with the same placeholders`() {
        for ((module, prefix) in SPOKEN) {
            val english = SourceTexts.texts(module) { it == "values" }.filterKeys { it.startsWith(prefix) }
            val spanish = SourceTexts.texts(module) { it.startsWith("values-es") }
            assertTrue("$module has spoken texts", english.isNotEmpty())
            for ((name, text) in english) {
                val translated = spanish[name]
                assertTrue("$module: $name has no Spanish", !translated.isNullOrBlank())
                assertEquals("$module: $name", SourceTexts.placeholders(text), SourceTexts.placeholders(translated!!))
            }
        }
    }

    private fun spokenLiterals(code: String): List<String> =
        SourceTexts.literals(code, SPOKEN_LITERAL).filter { WORD.containsMatchIn(SourceTexts.written(it)) }

    private companion object {
        val MODULE_ROOTS = listOf("app", "core", "data", "feature")

        /** The modules whose spoken texts came out of the code, and the prefix those texts share. */
        val SPOKEN = mapOf(
            "core/ui" to "cd_",
            "feature/library" to "library_cd_",
            "feature/nowplaying" to "np_cd_",
            "feature/search" to "search_cd_",
        )

        /** Stash's own services, switched off and on the phase 5 deletion list (docs/BORRADO_FASE_5.md). */
        val LEAVING = listOf(
            "feature/library/madeforyou/",
            "feature/library/share/SharedMixScreen.kt",
            "feature/nowplaying/handoff/",
            "feature/nowplaying/listen/",
            "feature/nowplaying/remote/",
        )

        /** Their last words on screens that stay. */
        val STASH_ONLY = setOf("Ask Stash Bot", "Stash Bot", "React")

        val SPOKEN_LITERAL = Regex(
            """(?:\b(?:contentDescription|stateDescription|onClickLabel|onLongClickLabel|paneTitle)\s*=\s*(?:if\s*\(.*?\)\s*)?""" +
                """|\bCustomAccessibilityAction\(\s*|\bonClick\(\s*label\s*=\s*)"((?:[^"\\]|\\.)*)"""",
        )
        val WORD = Regex("""\p{L}{2,}""")
    }
}
