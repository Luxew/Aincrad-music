package com.stash.feature.listening.recap

import com.stash.core.data.listening.DayRange
import com.stash.core.data.listening.ListeningRange
import com.stash.feature.listening.ListeningLabels
import com.stash.feature.listening.ListeningLabels.capitalized
import com.stash.feature.listening.ListeningWords
import com.stash.feature.listening.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.IsoFields

/**
 * The period a Recap story tells: one week, one calendar month or one calendar year. A period
 * still in progress is "so far".
 */
sealed class RecapPeriod {
    abstract val year: Int

    /** [month] 1..12. */
    data class MonthOf(override val year: Int, val month: Int) : RecapPeriod() {
        init {
            require(month in 1..12) { "month $month" }
        }
    }

    data class YearOf(override val year: Int) : RecapPeriod()

    /**
     * Monday to Sunday, wherever the phone is: the ISO week [week] (1..53) of the week-based [year], so a week has one name
     * and one recap even across New Year (Dec 28, 2026 – Jan 3, 2027 is week 53 of 2026).
     */
    data class WeekOf(override val year: Int, val week: Int) : RecapPeriod() {
        init {
            require(week in 1..weeksIn(year)) { "week $week of $year" }
        }

        val monday: LocalDate
            get() = LocalDate.of(year, 1, 4).with(DayOfWeek.MONDAY).plusWeeks(week - 1L)

        companion object {
            /** The week [date] is in. */
            fun of(date: LocalDate): WeekOf =
                WeekOf(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

            /** 52 or 53: December 28 is always in its year's last week. */
            fun weeksIn(year: Int): Int = LocalDate.of(year, 12, 28).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        }
    }

    /** The route's kind argument. */
    val kind: String get() = when (this) {
        is YearOf -> KIND_YEAR
        is MonthOf -> KIND_MONTH
        is WeekOf -> KIND_WEEK
    }

    /** The route's month argument: the month, the week's number for a week, 0 for a year. */
    val monthArg: Int get() = when (this) {
        is YearOf -> 0
        is MonthOf -> month
        is WeekOf -> week
    }

    /** The period's days, cut at [today] while it's in progress. */
    fun dayRange(today: Long): DayRange = when (this) {
        is YearOf -> ListeningRange.year(year, today)
        is MonthOf -> {
            val ym = YearMonth.of(year, month)
            val from = ym.atDay(1).toEpochDay()
            val to = minOf(ym.atEndOfMonth().toEpochDay(), today)
            DayRange(from, maxOf(from, to))
        }
        is WeekOf -> fullRange().let { DayRange(it.fromDay, maxOf(it.fromDay, minOf(it.toDay, today))) }
    }

    /** Every day of the period, finished or not (the calendar dots' grid). */
    fun fullRange(): DayRange = when (this) {
        is YearOf -> DayRange(LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())
        is MonthOf -> YearMonth.of(year, month).let { DayRange(it.atDay(1).toEpochDay(), it.atEndOfMonth().toEpochDay()) }
        is WeekOf -> monday.toEpochDay().let { DayRange(it, it + 6) }
    }

    /** True while [today] is inside the period (the recap is "so far"). */
    fun inProgress(today: Long): Boolean = today in fullRange()

    /** "October", "2026", or a week's days, "Dec 14 – Dec 20". */
    fun name(words: ListeningWords): String = when (this) {
        is YearOf -> "$year"
        is MonthOf -> Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, words.locale)
        // Named within its own year: no year, unless the week crosses New Year.
        is WeekOf -> fullRange().let { ListeningLabels.rangeCaption(it.fromDay, it.toDay, it.fromDay, words) }
    }

    /** "October 2026", "2026", "Dec 14, 2026 – Dec 20, 2026": the share images' footer. */
    fun longName(words: ListeningWords): String = when (this) {
        is YearOf -> "$year"
        is MonthOf -> ListeningLabels.date(fullRange().fromDay, words, R.string.listening_date_month)
        // Read from another year, the caption carries the years.
        is WeekOf -> fullRange().let { ListeningLabels.rangeCaption(it.fromDay, it.toDay, LocalDate.of(year + 5, 1, 1).toEpochDay(), words) }
    }

    /** What the story opens with, in big letters: "October", "2026", "Your week". */
    fun headline(words: ListeningWords): String =
        if (this is WeekOf) words.text(R.string.recap_week_headline) else name(words).capitalized(words.locale)

    /**
     * The story's title: "Your October", "Your October so far", "Your 2026", "Your week of Dec 14", "Your week so far".
     * The year in December is "Your 2026" (its featured month); earlier it's "so far".
     */
    fun title(today: Long, words: ListeningWords): String = title(soFar(today), today, words)

    /** [title] with "so far" already decided; a week's date carries its year when [today] is in another one. */
    internal fun title(soFar: Boolean, today: Long, words: ListeningWords): String = when {
        this is WeekOf && soFar -> words.text(R.string.recap_door_title_week_so_far)
        this is WeekOf -> words.text(R.string.recap_door_title_week, ListeningLabels.shortDay(monday.toEpochDay(), today, words))
        else -> words.text(if (soFar) R.string.recap_door_title_so_far else R.string.recap_door_title, name(words))
    }

    /** Whether [title] says "so far": the period runs on, and isn't a year in its December. */
    fun soFar(today: Long): Boolean =
        inProgress(today) && !(this is YearOf && LocalDate.ofEpochDay(today).monthValue == 12)

    companion object {
        const val KIND_MONTH = "month"
        const val KIND_YEAR = "year"
        const val KIND_WEEK = "week"

        /** The period a route names, or null when the arguments don't make one. */
        fun fromRoute(kind: String?, year: Int, month: Int): RecapPeriod? = when {
            year !in 1970..9999 -> null
            kind == KIND_YEAR -> YearOf(year)
            kind == KIND_MONTH && month in 1..12 -> MonthOf(year, month)
            kind == KIND_WEEK && month in 1..WeekOf.weeksIn(year) -> WeekOf(year, month)
            else -> null
        }
    }
}

/** One recap on Your listening's "Past recaps" row, with its listens. */
data class PastRecap(val period: RecapPeriod, val plays: Int)

/**
 * Which recap Home's door and Your listening's banner offer (PHASE3-STORY-SPEC "Which recaps
 * exist"). Pure: the caller counts listens per candidate and takes the first that qualifies.
 */
object RecapAvailability {

    /** A period needs this many listens for a recap (fewer makes a thin, sad story). */
    const val MIN_PLAYS = 20

    /** The year takes the door from December 1 to January 15 (the year just ended, in January). */
    const val YEAR_FEATURE_LAST_JANUARY_DAY = 15

    /** Last month stays on the door for the first week of a new month. */
    const val LAST_MONTH_DAYS = 7

    /** Last week is offered from Monday to Wednesday; from Thursday on, the week under way says more. */
    val LAST_WEEK_UNTIL: DayOfWeek = DayOfWeek.WEDNESDAY

    /** Past recaps lists the weeks of about a month, this one included; the months tell the rest. */
    const val RECENT_WEEKS = 4

    /**
     * Home's door, best first: December 1 – January 15 the year; then, in a month's first week,
     * last month; then, from Monday to Wednesday, last week; then this month so far.
     */
    fun doorCandidates(today: LocalDate): List<RecapPeriod> = buildList {
        featuredYear(today)?.let { add(RecapPeriod.YearOf(it)) }
        val months = monthCandidates(today)
        addAll(months.dropLast(1))
        if (today.dayOfWeek <= LAST_WEEK_UNTIL) add(RecapPeriod.WeekOf.of(today.minusWeeks(1)))
        add(months.last())
    }

    /**
     * Your listening's banner for the range on screen: the year for 12 months and All time (the
     * featured year in its window, else this year so far), the week for 7 days (last week or this
     * one first, see [LAST_WEEK_UNTIL]; the month when neither has enough), else the door's month.
     */
    fun bannerCandidates(today: LocalDate, range: ListeningRange): List<RecapPeriod> = when (range) {
        ListeningRange.Months12, ListeningRange.AllTime -> listOf(RecapPeriod.YearOf(featuredYear(today) ?: today.year))
        ListeningRange.Days7 -> {
            val weeks = listOf(RecapPeriod.WeekOf.of(today.minusWeeks(1)), RecapPeriod.WeekOf.of(today))
            (if (today.dayOfWeek <= LAST_WEEK_UNTIL) weeks else weeks.reversed()) + monthCandidates(today)
        }
        else -> monthCandidates(today)
    }

    /** The first candidate with enough listens ([playsIn] counts a candidate's), or null. */
    suspend fun firstQualifying(candidates: List<RecapPeriod>, playsIn: suspend (RecapPeriod) -> Int): RecapPeriod? =
        candidates.firstOrNull { playsIn(it) >= MIN_PLAYS }

    /**
     * Every recap the history holds, for Your listening's "Past recaps": the last [RECENT_WEEKS]
     * weeks and each month with [MIN_PLAYS] listens (this week and month too, "so far"), newest
     * first, then each FINISHED year with as many. [playsPerDay] is (epoch-day, listens) for the whole history.
     */
    fun pastRecaps(playsPerDay: List<Pair<Long, Int>>, today: LocalDate): List<PastRecap> {
        val byMonth = HashMap<RecapPeriod.MonthOf, Int>()
        val byYear = HashMap<Int, Int>()
        val weeks = (0 until RECENT_WEEKS).map { RecapPeriod.WeekOf.of(today.minusWeeks(it.toLong())) }
            .map { week -> PastRecap(week, playsPerDay.sumOf { (day, plays) -> if (day in week.fullRange()) plays else 0 }) }
            .filter { it.plays >= MIN_PLAYS }
        for ((day, plays) in playsPerDay) {
            val d = LocalDate.ofEpochDay(day)
            byMonth.merge(RecapPeriod.MonthOf(d.year, d.monthValue), plays, Int::plus)
            byYear.merge(d.year, plays, Int::plus)
        }
        val months = byMonth.filter { it.value >= MIN_PLAYS }
            .entries.sortedWith(compareByDescending<Map.Entry<RecapPeriod.MonthOf, Int>> { it.key.year }.thenByDescending { it.key.month })
            .map { PastRecap(it.key, it.value) }
        val years = byYear.filter { it.key < today.year && it.value >= MIN_PLAYS }
            .entries.sortedByDescending { it.key }
            .map { PastRecap(RecapPeriod.YearOf(it.key), it.value) }
        return weeks + months + years
    }

    /** The year featured on [today], or null outside December 1 – January 15. */
    fun featuredYear(today: LocalDate): Int? = when {
        today.monthValue == 12 -> today.year
        today.monthValue == 1 && today.dayOfMonth <= YEAR_FEATURE_LAST_JANUARY_DAY -> today.year - 1
        else -> null
    }

    private fun monthCandidates(today: LocalDate): List<RecapPeriod> {
        val current = RecapPeriod.MonthOf(today.year, today.monthValue)
        if (today.dayOfMonth > LAST_MONTH_DAYS) return listOf(current)
        val last = today.minusMonths(1)
        return listOf(RecapPeriod.MonthOf(last.year, last.monthValue), current)
    }
}
