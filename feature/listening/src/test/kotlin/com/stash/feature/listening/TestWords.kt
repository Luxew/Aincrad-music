package com.stash.feature.listening

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * The module's words read from its string files, so a test checks what the app shows: ids are matched to
 * names through [R], and the placeholders are filled in as Android does.
 */
internal class TestWords private constructor(private val strings: StringFile, override val locale: Locale) : ListeningWords {

    override fun text(id: Int, vararg args: Any): String {
        val raw = strings.texts.getValue(STRING_NAMES.getValue(id))
        return if (args.isEmpty()) raw else raw.format(locale, *args)
    }

    override fun count(id: Int, n: Int, vararg args: Any): String {
        val forms = strings.plurals.getValue(PLURAL_NAMES.getValue(id))
        val raw = forms.getValue(if (n == 1) "one" else "other")
        return if (args.isEmpty()) raw.format(locale, n) else raw.format(locale, *args)
    }

    companion object {
        /** The English texts, with [locale]'s dates and numbers. */
        fun english(locale: Locale = Locale.US) = TestWords(StringFile.ENGLISH, locale)

        /** The Spanish texts. */
        fun spanish(locale: Locale = Locale.forLanguageTag("es-ES")) = TestWords(StringFile.SPANISH, locale)

        private val STRING_NAMES = namesOf(R.string::class.java)
        private val PLURAL_NAMES = namesOf(R.plurals::class.java)

        private fun namesOf(type: Class<*>): Map<Int, String> =
            type.fields.filter { it.type == Int::class.javaPrimitiveType }.associate { it.getInt(null) to it.name }
    }
}

/** One of the module's strings.xml, unescaped. */
internal class StringFile private constructor(folder: String) {
    val texts: Map<String, String>

    /** Name to quantity ("one", "many", "other") to text. */
    val plurals: Map<String, Map<String, String>>

    init {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$folder/strings.xml")).documentElement
        texts = root.children("string").associate { it.getAttribute("name") to unescape(it.textContent) }
        plurals = root.children("plurals").associate { plural ->
            plural.getAttribute("name") to plural.children("item").associate { it.getAttribute("quantity") to unescape(it.textContent) }
        }
    }

    private fun Element.children(tag: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == tag }

    private fun unescape(raw: String): String = raw
        .replace(UNICODE) { it.groupValues[1].toInt(16).toChar().toString() }
        .replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n")

    companion object {
        private val UNICODE = Regex("""\\u([0-9A-Fa-f]{4})""")

        val ENGLISH = StringFile("values")
        val SPANISH = StringFile("values-es-rES")
    }
}
