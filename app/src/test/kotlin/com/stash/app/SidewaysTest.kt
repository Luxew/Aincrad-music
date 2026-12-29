package com.stash.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * With the phone on its side a cover as wide as the page is twice as tall as the screen, and two cards across are as tall
 * as it. Neither shows with the phone upright, so nobody sees it while writing them.
 *
 * Reads the sources themselves, as [LargeTextTest] does.
 */
class SidewaysTest {

    private val sources: List<File> by lazy {
        LargeTextTest.MODULE_ROOTS.flatMap(SourceTexts::kotlinSources)
            .filter { file -> LargeTextTest.LEAVING.none { it in file.invariantSeparatorsPath } }
    }

    private fun flagged(scan: (String) -> List<Int>): List<String> {
        assertTrue("the sources were read", sources.size > 1_000)
        return sources.flatMap { file -> scan(SourceCalls.codeOnly(file.readText())).map { "${file.name}:$it" } }
    }

    @Test fun `a page's cover makes room for its words`() {
        assertEquals("put the cover and the words in a CoverHeader", emptyList<String>(), flagged(::pageWideCovers))
    }

    @Test fun `grids use the width they have`() {
        assertEquals("use CardCells(), or TileRows for a short list", emptyList<String>(), flagged(::fixedGrids))
    }

    @Test fun `the scan tells a page's cover from a tile's`() {
        val code = SourceCalls.codeOnly(
            """
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) { Cover(); IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding()) {} }
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) { Cover() }
            CoverHeader { Box { Cover(); IconButton(onClick = onBack, modifier = Modifier.statusBarsPadding()) {} } }
            LazyVerticalGrid(columns = GridCells.Fixed(2)) {}
            LazyVerticalGrid(columns = CardCells()) {}
            """.trimIndent(),
        )
        assertEquals(listOf(1), pageWideCovers(code))
        assertEquals(listOf(4), fixedGrids(code))
    }

    /** A cover as wide as the page with a Back button on it, kept clear of the status bar: the top of a page. */
    private fun pageWideCovers(code: String): List<Int> =
        SourceCalls.of(code, "Box").filter { WIDE_COVER.containsMatchIn(it.args) && "statusBarsPadding" in it.body }.map { it.line }

    private fun fixedGrids(code: String): List<Int> =
        code.lines().withIndex().filter { "GridCells.Fixed(" in it.value }.map { it.index + 1 }

    private companion object {
        val WIDE_COVER = Regex("""fillMaxWidth\(\)\s*\.aspectRatio\(""")
    }
}
