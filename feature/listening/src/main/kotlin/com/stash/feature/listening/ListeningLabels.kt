package com.stash.feature.listening

import com.stash.core.data.listening.ListeningRange
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The words "Your listening" shows: day titles, counts, lengths, times and ages. Pure (no Android),
 * so every label is unit-tested; the screens pass the words ([ListeningWords], in the app's language),
 * the zone and the phone's 12/24-hour setting in.
 */
internal object ListeningLabels {

    /** "Today", "Yesterday", "Sat, Oct 11", or "Sat, Oct 11, 2025" outside the current year. */
    fun dayTitle(day: Long, today: Long, words: ListeningWords): String = when (day) {
        today -> words.text(R.string.listening_day_today)
        today - 1 -> words.text(R.string.listening_day_yesterday)
        else -> absoluteDay(day, today, words).capitalized(words.locale)
    }

    /**
     * A date without the relative words, for labels that outlive the day they were made on (the
     * "Playing from" line of a saved queue): "Sat, Oct 11" (+ year outside the current one).
     */
    fun absoluteDay(day: Long, today: Long, words: ListeningWords): String =
        date(day, words, if (sameYear(day, today)) R.string.listening_date_weekday else R.string.listening_date_weekday_year)

    /** "1 play", "12 plays". */
    fun plays(count: Int, words: ListeningWords): String = words.count(R.plurals.listening_plays, count)

    /** [plays] for a narrow place (a row's right side, under a small cover): the word cut short where it is long. */
    fun playsShort(count: Int, words: ListeningWords): String = words.count(R.plurals.listening_plays_short, count)

    /**
     * Listening time, rounded to the minute, the one format every listening screen uses: "47 min",
     * "2 h", "2 h 5 min", "1,234 h 5 min". Under a minute reads "1 min" (a day with a listen is
     * never "0 min"); nothing at all reads "0 min".
     */
    fun listenTime(ms: Long, words: ListeningWords): String {
        val minutes = if (ms <= 0) 0L else ((ms + 30_000) / 60_000).coerceAtLeast(1)
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0L -> words.text(R.string.listening_time_minutes, words.number(m))
            m == 0L -> words.text(R.string.listening_time_hours, words.number(h))
            else -> words.text(R.string.listening_time_hours_minutes, words.number(h), words.number(m))
        }
    }

    /** [time] as it is, or "about 47 min" when some of it is [estimated] from song length. */
    fun aboutTime(time: String, estimated: Boolean, words: ListeningWords): String =
        if (estimated) words.text(R.string.listening_about_time, time) else time

    /** A top row's numbers: "23 plays · 1 h 12 min" ("1 play" when the time is unknown). */
    fun playsAndTime(plays: Int, listenedMs: Long, words: ListeningWords): String =
        if (listenedMs <= 0) plays(plays, words) else "${plays(plays, words)} · ${listenTime(listenedMs, words)}"

    /** A range as its chip names it: "7 days", "All time". */
    fun range(range: ListeningRange, words: ListeningWords): String = words.text(
        when (range) {
            ListeningRange.Today -> R.string.listening_day_today
            ListeningRange.Days7 -> R.string.listening_range_7_days
            ListeningRange.Days30 -> R.string.listening_range_30_days
            ListeningRange.Months3 -> R.string.listening_range_3_months
            ListeningRange.Months6 -> R.string.listening_range_6_months
            ListeningRange.Months12 -> R.string.listening_range_12_months
            ListeningRange.AllTime -> R.string.listening_range_all_time
            is ListeningRange.Custom -> R.string.listening_range_custom
        },
    )

    /**
     * The dates a range covers: "Sep 19 – Oct 18", one date for a single day, and the years
     * when the range isn't within the current year ("Dec 2, 2025 – Oct 18, 2026").
     */
    fun rangeCaption(fromDay: Long, toDay: Long, today: Long, words: ListeningWords): String {
        val pattern = if (sameYear(fromDay, today) && sameYear(toDay, today)) {
            R.string.listening_date_short
        } else {
            R.string.listening_date_short_year
        }
        return if (fromDay == toDay) date(toDay, words, pattern) else "${date(fromDay, words, pattern)} – ${date(toDay, words, pattern)}"
    }

    /** An hour of the day for the listening clock: "9 PM", "12 AM", or "21:00". */
    fun hour(hour: Int, use24Hour: Boolean, words: ListeningWords): String =
        LocalTime.of(hour.coerceIn(0, 23), 0).format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h a", words.locale))

    /** "5-day streak", "1-day streak". */
    fun streak(days: Int, words: ListeningWords): String = words.count(R.plurals.listening_streak, days)

    /** "1 day", "12 days". */
    fun days(count: Int, words: ListeningWords): String = words.count(R.plurals.listening_days, count)

    /** "1 time", "9 times". */
    fun times(count: Int, words: ListeningWords): String = words.count(R.plurals.listening_times, count)

    /** A short date for highlights: "Oct 11" (+ year outside the current one). */
    fun shortDay(day: Long, today: Long, words: ListeningWords): String =
        date(day, words, if (sameYear(day, today)) R.string.listening_date_short else R.string.listening_date_short_year)

    /** A day header's line after the title: "12 plays · 47 min"; null when the counts aren't known. */
    fun daySummary(plays: Int?, listenedMs: Long?, words: ListeningWords): String? =
        if (plays == null || plays <= 0) null else playsAndTime(plays, listenedMs ?: 0, words)

    /**
     * The clock time a listen started, "9:41 PM" or "21:41". [localMinute] is the minute stamped
     * where the listener was (v59); without one, [startedAtMs] is read in [zone].
     */
    fun timeOfDay(
        localMinute: Int?,
        startedAtMs: Long,
        use24Hour: Boolean,
        words: ListeningWords,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val time = if (localMinute != null && localMinute in 0 until MINUTES_PER_DAY) {
            LocalTime.of(localMinute / 60, localMinute % 60)
        } else {
            Instant.ofEpochMilli(startedAtMs).atZone(zone).toLocalTime()
        }
        return time.format(DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm a", words.locale))
    }

    /**
     * Where a listen came from when it wasn't this phone, as a short tag for its row: null for this
     * phone's own. Imports name their service, and a Stash on the web library file says "Web". A
     * listen from another device of this Stash (mirrored, or sent) is named as this phone knows that
     * device ([names]: its verified device list, by device id, with this phone's nicknames), as the
     * desktop and the web do; a device not in that list (removed since, or not verified here) is
     * "Another device", never a guess at what it was.
     */
    fun origin(originDevice: String?, names: Map<String, String>, words: ListeningWords): String? = when {
        originDevice == null -> null
        originDevice == "import:lastfm" -> "Last.fm"
        originDevice == "import:listenbrainz" -> "ListenBrainz"
        originDevice == ORIGIN_FILE -> words.text(R.string.listening_origin_web)
        // A device this phone has no name for: the desktop's words ("another device").
        else -> names[originDevice]?.trim()?.takeIf { it.isNotEmpty() } ?: words.text(R.string.listening_origin_other)
    }

    /** A History row's trailing text: "9:41 PM", or "Studio Laptop · 2:23 AM" for a listen from elsewhere. */
    fun rowTrailing(time: String, origin: String?): String = if (origin == null) time else "$origin · $time"

    /**
     * How long ago, for "Last played …": "just now", "5 min ago", "3 h ago", "yesterday",
     * "4 days ago", then the date ("Oct 11", with the year outside the current one).
     */
    fun ago(thenMs: Long, nowMs: Long, words: ListeningWords, zone: ZoneId = ZoneId.systemDefault()): String {
        val minutes = ((nowMs - thenMs).coerceAtLeast(0)) / 60_000
        val thenDay = Instant.ofEpochMilli(thenMs).atZone(zone).toLocalDate().toEpochDay()
        val nowDay = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()
        val days = nowDay - thenDay
        return when {
            minutes < 1 -> words.text(R.string.listening_ago_now)
            minutes < 60 -> words.text(R.string.listening_ago_minutes, minutes.toInt())
            days == 0L -> words.text(R.string.listening_ago_hours, (minutes / 60).toInt())
            days == 1L -> words.text(R.string.listening_ago_yesterday)
            days < 7 -> words.count(R.plurals.listening_ago_days, days.toInt())
            else -> shortDay(thenDay, nowDay, words)
        }
    }

    /** [day] written with the date pattern [pattern] (a string, so each language puts the day and the month in its order). */
    fun date(day: Long, words: ListeningWords, pattern: Int): String =
        LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern(words.text(pattern), words.locale))

    /** With a capital first: dates and months are written in lower case in Spanish, but not where they start a line. */
    fun String.capitalized(locale: Locale): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

    private fun sameYear(day: Long, today: Long): Boolean =
        LocalDate.ofEpochDay(day).year == LocalDate.ofEpochDay(today).year

    private const val MINUTES_PER_DAY = 1440

    /** The `origin_device` of plays imported from a Stash library file (`WebLibraryImporter.ORIGIN_FILE`). */
    private const val ORIGIN_FILE = com.stash.core.data.weblibrary.WebLibraryImporter.ORIGIN_FILE
}
