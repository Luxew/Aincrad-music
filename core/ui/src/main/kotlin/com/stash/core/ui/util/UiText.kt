package com.stash.core.ui.util

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * A text named by its string resource and what goes in it, for a ViewModel to send and the screen to write. The ViewModel
 * can't write it itself: below Android 13 the application context keeps the phone's language, not the one picked for the app.
 *
 * Made with [uiText], [uiPlural] or [writtenText]. [args] fill the text's placeholders in order; one of them can be a [UiText]
 * too, written in the same language. With a [count], [id] is a plural.
 */
data class UiText(val id: Int, val args: List<Any> = emptyList(), val count: Int? = null) {

    /** The text in [resources]' language: the screen's own (`LocalContext.current.resources`). */
    fun resolve(resources: Resources): String {
        val filled = args.map { if (it is UiText) it.resolve(resources) else it }.toTypedArray()
        return when {
            id == WRITTEN -> filled.single().toString()
            count != null -> resources.getQuantityString(id, count, *filled)
            filled.isEmpty() -> resources.getString(id)
            else -> resources.getString(id, *filled)
        }
    }

    internal companion object {
        /** The [id] of a text that names no resource. */
        const val WRITTEN = 0
    }
}

/** [UiText] with its arguments written one after another, as `getString` takes them. */
fun uiText(@StringRes id: Int, vararg args: Any): UiText = UiText(id, args.toList())

/** The form of plural [id] for [count], which fills its placeholder; [args], when given, fill the placeholders instead. */
fun uiPlural(@PluralsRes id: Int, count: Int, vararg args: Any): UiText =
    UiText(id, if (args.isEmpty()) listOf(count) else args.toList(), count)

/** A text that arrives already written (a name, or what another part of the app says), shown as it is. */
fun writtenText(text: String): UiText = UiText(UiText.WRITTEN, listOf(text))
