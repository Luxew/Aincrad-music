package com.stash.core.data.smartmix

import com.stash.core.data.genre.GenreNormalizer
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The mixes kept on the phone and renewed on their own, in the order Home shows them. */
enum class MixKind(val key: String, private val daily: Boolean = false) {
    WEEKLY("weekly"),
    DISCOVER("discover", daily = true),
    MY_TASTE("my_taste"),
    GENRE("genre");

    /** Whether one last made on [madeOn] is to be made again: every day, or in a week that starts on Monday. */
    fun isDue(madeOn: LocalDate?, today: LocalDate): Boolean = when {
        madeOn == null -> true
        daily -> madeOn != today
        else -> weekOf(madeOn) != weekOf(today)
    }

    private fun weekOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

/** One mix: its kind, and the genre of a Genre Mix. */
data class MixKey(val kind: MixKind, val genre: String? = null) {
    init { require((kind == MixKind.GENRE) == !genre.isNullOrBlank()) { "only a Genre Mix has a genre: $kind $genre" } }

    /** What it is stored under. */
    override fun toString(): String = if (genre == null) kind.key else kind.key + ":" + genre

    /** Its playlist's source id, which tells it from the listener's playlists and the Mix Builder's. */
    val sourceId: String get() = SOURCE_PREFIX + this

    /** What its playlist is called. The kinds keep one name in every language, as Daily Discover does. */
    val name: String
        get() = when (kind) {
            MixKind.WEEKLY -> "Weekly Mix"
            MixKind.DISCOVER -> "Discover Mix"
            MixKind.MY_TASTE -> "My Taste"
            MixKind.GENRE -> GenreNormalizer.displayName(genre.orEmpty()) + " Mix"
        }

    companion object {
        const val SOURCE_PREFIX = "smart_mix_"

        fun parse(text: String): MixKey? {
            val kind = MixKind.entries.firstOrNull { it.key == text.substringBefore(':') } ?: return null
            val genre = text.substringAfter(':', "").ifBlank { null }
            return if ((kind == MixKind.GENRE) == (genre != null)) MixKey(kind, genre) else null
        }

        /** The mix a playlist is, by its source id; null for any other playlist. */
        fun ofPlaylist(sourceId: String): MixKey? =
            if (sourceId.startsWith(SOURCE_PREFIX)) parse(sourceId.removePrefix(SOURCE_PREFIX)) else null
    }
}

/** How far from what the listener knows a mix goes, as they chose for its kind. */
@Serializable
enum class MixLeaning(val key: String) {
    FAMILIAR("familiar"),
    BALANCED("balanced"),
    VARIED("varied");

    companion object {
        fun fromKey(key: String?): MixLeaning = entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

/** What a mix was made with: with its dice and its songs, enough to tell why it came out as it did. */
@Serializable
data class MixParams(
    /** The days whose listening it was made from, both included, as ISO dates. Only the Weekly Mix has them. */
    val from: String? = null,
    val to: String? = null,
    /** The artists it started from. */
    val seeds: List<String> = emptyList(),
    /** Made only from what was on the phone. */
    val onPhone: Boolean = false,
    val leaning: MixLeaning = MixLeaning.BALANCED,
)
