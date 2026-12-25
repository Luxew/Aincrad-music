package com.stash.feature.listening.recap

import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import com.stash.core.data.lastfm.recap.LastFmRecapException
import com.stash.feature.listening.ListeningWords
import com.stash.feature.listening.R
import com.stash.feature.listening.recap.lastfm.LastFmRecapProgress

/** Whose listening a Recap story tells. */
enum class RecapSource {
    /** The phone's own history: every recap the app offers. */
    STASH,

    /** The user's Last.fm scrobbles: nothing in the app opens it since phase 2 of the Smart Mix plan; phase 5 deletes it. */
    LASTFM,
}

/**
 * The words that change with a recap's source, so the same cards and share images say whose
 * listening it is. A Last.fm recap is labelled Last.fm everywhere (owner rule): its title ("Your
 * October on Last.fm"), its intro ("You scrobbled"), a "Scrobbles from Last.fm" credit on the
 * intro and summary, and every share image's footer ("Aincrad Music · Last.fm · October 2026"). It has no
 * end actions: its songs may not be in the library.
 */
data class RecapVoice(val source: RecapSource) {
    private val lastFm: Boolean get() = source == RecapSource.LASTFM

    /** "Your October" → "Your October on Last.fm". */
    fun title(base: String, words: ListeningWords): String = if (lastFm) words.text(R.string.recap_lastfm_title, base) else base

    /** The intro card's lead-in before the big number ("You pressed play / 142 / times."). */
    @get:StringRes
    val introLead: Int get() = if (lastFm) R.string.recap_lastfm_intro_lead else R.string.recap_intro_lead

    /** The intro card's whole sentence, for TalkBack. */
    fun introSentence(count: Int, words: ListeningWords): String =
        words.text(if (lastFm) R.string.recap_lastfm_intro_spoken else R.string.recap_intro_spoken, words.number(count.toLong()))

    /** The data credit on the intro and summary cards, or null for Stash's own listening. */
    @get:StringRes
    val credit: Int? get() = if (lastFm) LastFmRecapVoice.CREDIT else null

    /** The share images' footer. */
    fun footer(longName: String): String = if (lastFm) "Aincrad Music · Last.fm · $longName" else "Aincrad Music · $longName"

    /** The share image's file-name prefix. */
    val filePrefix: String get() = if (lastFm) "stash lastfm" else "stash"

    /** "Play your top songs" and "Save as playlist" under the summary (library songs only). */
    val endActions: Boolean get() = !lastFm

    companion object {
        val Stash = RecapVoice(RecapSource.STASH)
        val LastFm = RecapVoice(RecapSource.LASTFM)
    }
}

/** What a recap story is called: its [period] as seen on [today] ("so far" while it runs on), in the words of its source. */
data class RecapTitle(val period: RecapPeriod, val today: Long, val voice: RecapVoice = RecapVoice.Stash) {
    /** "Your October so far", "Your October on Last.fm". */
    fun text(words: ListeningWords): String = voice.title(period.title(today, words), words)

    /** The share images' footer: "Aincrad Music · October 2026" / "Aincrad Music · Last.fm · October 2026". */
    fun footer(words: ListeningWords): String = voice.footer(period.longName(words))
}

/** The story's voice for the cards drawn under it (on screen and in share images). */
internal val LocalRecapVoice = staticCompositionLocalOf { RecapVoice.Stash }

/** The Last.fm recap's loading and empty-state lines (calm, never an error dump). */
internal object LastFmRecapVoice {
    @get:StringRes
    val CREDIT: Int get() = R.string.recap_lastfm_credit

    @get:StringRes
    val NOT_CONNECTED: Int get() = R.string.recap_lastfm_not_connected

    /** Takes [RecapAvailability.MIN_PLAYS]. */
    @get:StringRes
    val NOT_ENOUGH: Int get() = R.string.recap_lastfm_not_enough

    fun progressLine(progress: LastFmRecapProgress, words: ListeningWords): String = when (progress) {
        is LastFmRecapProgress.Reading -> when {
            progress.read <= 0 -> words.text(R.string.recap_lastfm_reading)
            progress.expected > 0 -> words.text(
                R.string.recap_lastfm_reading_of,
                words.number(minOf(progress.read, progress.expected).toLong()),
                words.number(progress.expected.toLong()),
            )
            else -> words.text(R.string.recap_lastfm_reading_so_far, words.number(progress.read.toLong()))
        }
        LastFmRecapProgress.Finishing -> words.text(R.string.recap_lastfm_finishing)
    }

    @StringRes
    fun failure(reason: LastFmRecapException.Reason?): Int = when (reason) {
        LastFmRecapException.Reason.PRIVATE -> R.string.recap_lastfm_private
        LastFmRecapException.Reason.NOT_FOUND -> R.string.recap_lastfm_not_found
        LastFmRecapException.Reason.OFFLINE -> R.string.recap_lastfm_offline
        LastFmRecapException.Reason.BUSY -> R.string.recap_lastfm_busy
        LastFmRecapException.Reason.FAILED, null -> R.string.recap_lastfm_failed
    }

    fun canRetry(reason: LastFmRecapException.Reason): Boolean =
        reason != LastFmRecapException.Reason.PRIVATE && reason != LastFmRecapException.Reason.NOT_FOUND
}
