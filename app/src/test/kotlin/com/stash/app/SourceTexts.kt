package com.stash.app

import java.io.File

/** Reads the project's own sources and string files, for the tests that watch over the app's words. */
internal object SourceTexts {

    private val ROOT = File("..")
    private val ENTRY = Regex("""<(string|plurals) name="([^"]+)"[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val QUANTITY = Regex("""quantity="(\w+)"""")
    private val PLACEHOLDER = Regex("""%(?:\d+\$)?[sd]""")
    private val TEMPLATE = Regex("""\$\{[^}]*\}?|\$\w+""")

    /** The Kotlin files of the module or folder of modules at [dir], tests aside. */
    fun kotlinSources(dir: String): List<File> = File(ROOT, dir).walkTopDown()
        .onEnter { it.name != "build" && it.name != "test" && it.name != "androidTest" }
        .filter { it.extension == "kt" && "/src/main/" in it.invariantSeparatorsPath }
        .toList()

    /** What [pattern]'s first group finds in [code]'s lines, comments aside. */
    fun literals(code: String, pattern: Regex): List<String> = code.lineSequence()
        .filterNot { line -> line.trimStart().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
        .flatMap { pattern.findAll(it) }
        .map { it.groupValues[1] }
        .toList()

    /** [literal] without its templates: the words that are written there. */
    fun written(literal: String): String = literal.replace(TEMPLATE, "")

    /** Name to text, plurals by all their forms, of [module]'s string files in the folders [folder] accepts. */
    fun texts(module: String, folder: (String) -> Boolean): Map<String, String> =
        File(ROOT, "$module/src/main/res").listFiles { f -> f.isDirectory && folder(f.name) }.orEmpty()
            .map { File(it, "strings.xml") }
            .filter { it.exists() }
            .flatMap { file -> ENTRY.findAll(file.readText()).map { it.groupValues[2] to it.groupValues[3] } }
            .toMap()

    fun placeholders(text: String): Set<String> = PLACEHOLDER.findAll(text).map { it.value }.toSet()

    /** The forms a plural has ("one", "other"); none for a plain text. */
    fun quantities(text: String): Set<String> = QUANTITY.findAll(text).map { it.groupValues[1] }.toSet()
}
