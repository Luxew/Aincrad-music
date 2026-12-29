package com.stash.app

import androidx.compose.foundation.layout.heightIn
import com.stash.core.ui.text.heightForFont
import com.stash.core.ui.text.scrollingText
import com.stash.core.ui.text.scrollsIfTall
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * With the phone's font at its largest, a sheet or a dialog that doesn't scroll hides its last options, and a bar or a
 * button with a fixed height cuts its words. Neither shows at the normal font, so nobody sees it while writing them.
 *
 * Reads the sources themselves, as [TalkBackTextTest] does.
 */
class LargeTextTest {

    private val sources: List<File> by lazy {
        MODULE_ROOTS.flatMap(SourceTexts::kotlinSources).filter { file -> LEAVING.none { it in file.invariantSeparatorsPath } }
    }

    private fun flagged(scan: (String) -> List<SourceCalls.Call>): List<String> {
        assertTrue("the sources were read", sources.size > 1_000)
        return sources.flatMap { file -> scan(SourceCalls.codeOnly(file.readText())).map { "${file.name}:${it.line} ${it.name}" } }
    }

    @Test fun `every sheet scrolls`() {
        assertEquals("give their column Modifier.scrollsIfTall()", emptyList<String>(), flagged(::sheetsThatStay))
    }

    @Test fun `every dialog's text scrolls`() {
        assertEquals("write text = scrollingText { … }", emptyList<String>(), flagged(::dialogsThatStay))
    }

    @Test fun `nothing with words has a fixed height`() {
        val fixed = flagged(::fixedHeights).filterNot { it.replace(LINE, "") in FIXED_ON_PURPOSE }
        assertEquals("use heightIn(min = …), or heightForFont for a button under 48 dp", emptyList<String>(), fixed)
    }

    @Test fun `the scan tells what scrolls and grows from what doesn't`() {
        val code = SourceCalls.codeOnly(
            """
            ModalBottomSheet(onDismissRequest = { close() }) { Column { Text("one") } }
            ModalBottomSheet(onDismissRequest = { close() }) { Column(Modifier.scrollsIfTall()) { Text("two") } }
            AlertDialog(title = { Text("a") }, text = { Text("three ${'$'}{names.joinToString(")") { it }} (") })
            AlertDialog(title = { Text("b") }, text = scrollingText { Text("four") })
            AlertDialog(text = { Column(Modifier.verticalScroll(state)) { Text("five") } })
            Button(onClick = {}, modifier = Modifier.height(52.dp)) { Text("six") }
            Row(Modifier.heightIn(min = 52.dp)) { Text("seven") }
            Box(Modifier.height(3.dp)) { Bar() }
            // Row(Modifier.height(20.dp)) { Text("a comment") }
            """.trimIndent(),
        )
        assertEquals(listOf(1), sheetsThatStay(code).map { it.line })
        assertEquals(listOf(3), dialogsThatStay(code).map { it.line })
        assertEquals(listOf(6), fixedHeights(code).map { it.line })
    }

    private fun sheetsThatStay(code: String): List<SourceCalls.Call> =
        SourceCalls.of(code, "ModalBottomSheet").filterNot { SCROLLS.containsMatchIn(it.body) }

    private fun dialogsThatStay(code: String): List<SourceCalls.Call> =
        SourceCalls.of(code, "AlertDialog").filter { dialog ->
            val text = SourceCalls.blockArgument(dialog.args, "text")
            text != null && !SCROLLS.containsMatchIn(text)
        }

    private fun fixedHeights(code: String): List<SourceCalls.Call> =
        HOLDERS.flatMap { SourceCalls.of(code, it) }.filter { FIXED_HEIGHT.containsMatchIn(it.args) && WORDS.containsMatchIn(it.body) }

    internal companion object {
        val MODULE_ROOTS = listOf("app", "core", "data", "feature")

        /** Stash's own services, switched off and on the phase 5 deletion list (docs/BORRADO_FASE_5.md). */
        val LEAVING = listOf(
            "feature/community/",
            "feature/library/madeforyou/",
            "feature/library/share/Share",
            "feature/nowplaying/handoff/",
            "feature/nowplaying/listen/",
            "feature/nowplaying/remote/",
            "feature/nowplaying/session/",
            "feature/record/lastfm/",
            "feature/settings/account/",
            "feature/settings/weblink/",
            "feature/settings/SupporterSection.kt",
        )

        /** The playlist cards, whose names have room for their lines at the largest font, and «Ask Stash Bot», which is leaving. */
        val FIXED_ON_PURPOSE = setOf("LibraryScreen.kt Box", "MixBuilderScreen.kt Row")
        val LINE = Regex(""":\d+""")

        val HOLDERS = listOf("Row", "Box", "Column", "Surface", "Button", "TextButton", "OutlinedButton", "FilledTonalButton")
        val FIXED_HEIGHT = Regex("""\.height\(\s*\d+(?:\.\d+)?\.dp\s*\)""")
        val WORDS = Regex("""\bText\(""")

        /** What makes a column scroll, and the contents that bring their own scroll. */
        val SCROLLS = Regex(
            """\b(?:scrollsIfTall|verticalScroll|LazyColumn|LazyVerticalGrid)\b""" +
                """|\b(?:TrackOptionsSheet|UpdateSheetContent|NotMadeByStashContent)\(""",
        )
    }
}
