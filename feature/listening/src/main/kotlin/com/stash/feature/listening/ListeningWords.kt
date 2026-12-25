package com.stash.feature.listening

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.text.NumberFormat
import java.util.Locale

/**
 * The words of the listening screens, in the app's language. [ResourceWords] reads them from the
 * module's strings; the unit tests read the same files without Android, so what builds a label
 * ([ListeningLabels], the recap's titles and lines) is still tested with its real words.
 *
 * The screens get theirs from [listeningWords]. A view model has none: the app's language is only
 * sure on the screen (below Android 13 the application's context keeps the phone's), so it holds data
 * and string ids, and takes the words from the screen where a text leaves it (a queue's "Playing
 * from" line, a saved playlist's name).
 */
interface ListeningWords {
    /** The language of the words, with the listener's region when it is theirs: dates, hours and numbers follow it. */
    val locale: Locale

    /** The string [id] with [args] in its placeholders. */
    fun text(@StringRes id: Int, vararg args: Any): String

    /** The plural [id] for [n]; its placeholders take [args], or [n] when there are none. */
    fun count(@PluralsRes id: Int, n: Int, vararg args: Any): String

    /** [n] in full with the language's grouping: "1,234", "1.234". */
    fun number(n: Long): String = NumberFormat.getIntegerInstance(locale).format(n)
}

/** [ListeningWords] from the module's strings, in [resources]' language. */
internal class ResourceWords(private val resources: Resources) : ListeningWords {

    /**
     * The first of the listener's languages that these strings are in. Not simply their first one: a phone in a
     * language the app isn't translated to shows the English strings, and their dates have to be English too (the
     * week still starts on the day it does in their region).
     */
    override val locale: Locale = run {
        val language = resources.getString(R.string.listening_language)
        val chosen = resources.configuration.locales
        (0 until chosen.size()).map { chosen[it] }.firstOrNull { it.language == language }
            ?: Locale.Builder().setLanguage(language).setRegion(chosen[0].country).build()
    }

    override fun text(id: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)

    override fun count(id: Int, n: Int, vararg args: Any): String =
        if (args.isEmpty()) resources.getQuantityString(id, n, n) else resources.getQuantityString(id, n, *args)
}

/** The words in the screen's language; new ones when it changes. */
@Composable
internal fun listeningWords(): ListeningWords {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { ResourceWords(context.resources) }
}
