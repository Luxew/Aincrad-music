package com.stash.feature.library.mixbuilder

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.stash.feature.library.R

/** Mood id -> emblem icon, in Stash's Material-outlined icon language. */
val MoodEmblems: Map<String, ImageVector> = mapOf(
    "chill" to Icons.Outlined.Bedtime,
    "energetic" to Icons.Outlined.Bolt,
    "focus" to Icons.Outlined.CenterFocusStrong,
    "party" to Icons.Outlined.Celebration,
    "melancholy" to Icons.Outlined.Grain,
    "romantic" to Icons.Outlined.Favorite,
)

/** The mood's name on screen; its id in title case for one that has no text yet. */
@Composable
internal fun moodLabel(key: String): String = when (key) {
    "chill" -> stringResource(R.string.library_mood_chill)
    "energetic" -> stringResource(R.string.library_mood_energetic)
    "focus" -> stringResource(R.string.library_mood_focus)
    "party" -> stringResource(R.string.library_mood_party)
    "melancholy" -> stringResource(R.string.library_mood_melancholy)
    "romantic" -> stringResource(R.string.library_mood_romantic)
    else -> key.replaceFirstChar { it.uppercase() }
}
