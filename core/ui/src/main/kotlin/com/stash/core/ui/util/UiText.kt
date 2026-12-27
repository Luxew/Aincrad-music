package com.stash.core.ui.util

import android.content.res.Resources
import androidx.annotation.StringRes

/**
 * A text named by its string resource and what goes in it, for a ViewModel to send and the screen to write. The ViewModel
 * can't write it itself: below Android 13 the application context keeps the phone's language, not the one picked for the app.
 *
 * [args] fill the text's placeholders in order. One of them can be a [UiText] too, written in the same language.
 */
data class UiText(@StringRes val id: Int, val args: List<Any> = emptyList()) {

    /** The text in [resources]' language: the screen's own (`LocalContext.current.resources`). */
    fun resolve(resources: Resources): String =
        if (args.isEmpty()) {
            resources.getString(id)
        } else {
            resources.getString(id, *args.map { if (it is UiText) it.resolve(resources) else it }.toTypedArray())
        }
}

/** [UiText] with its arguments written one after another, as `getString` takes them. */
fun uiText(@StringRes id: Int, vararg args: Any): UiText = UiText(id, args.toList())
