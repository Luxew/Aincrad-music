package com.stash.feature.listening.history

import androidx.annotation.StringRes
import com.stash.feature.listening.ListeningLabels
import com.stash.feature.listening.ListeningWords
import com.stash.feature.listening.R

/** Something History says once, in a snackbar; the screen words it ([text]) in the app's language. */
sealed interface HistoryMessage {
    /** One of the module's strings, as it is. */
    data class Fixed(@param:StringRes val id: Int) : HistoryMessage

    /** The whole of [day] left the history (as seen on [today]). */
    data class DayRemoved(val day: Long, val today: Long) : HistoryMessage

    /** A search had no match on or before [day], the day asked for: the list shows the nearest one after it. */
    data class NearestAfter(val day: Long, val today: Long) : HistoryMessage

    /** Words that came from elsewhere (why a radio didn't start). */
    data class Plain(val text: String) : HistoryMessage
}

/** This message in words: "Removed from history", "Removed today from history", "Removed Sat, Oct 11 from history". */
internal fun HistoryMessage.text(words: ListeningWords): String = when (this) {
    is HistoryMessage.Fixed -> words.text(id)
    is HistoryMessage.DayRemoved -> when (day) {
        today -> words.text(R.string.listening_history_removed_today)
        today - 1 -> words.text(R.string.listening_history_removed_yesterday)
        else -> words.text(R.string.listening_history_removed_day, ListeningLabels.absoluteDay(day, today, words))
    }
    is HistoryMessage.NearestAfter ->
        words.text(R.string.listening_history_nearest_after, ListeningLabels.absoluteDay(day, today, words))
    is HistoryMessage.Plain -> text
}

/** The question before a whole day is removed: "Remove Today from your history?". */
internal fun removeDayQuestion(day: Long, today: Long, words: ListeningWords): String = when (day) {
    today -> words.text(R.string.listening_history_remove_today_title)
    today - 1 -> words.text(R.string.listening_history_remove_yesterday_title)
    else -> words.text(R.string.listening_history_remove_day_title, ListeningLabels.absoluteDay(day, today, words))
}
