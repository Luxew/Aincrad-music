package com.stash.feature.listening

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.stash.core.data.listening.ListeningRange
import com.stash.feature.listening.FakeHistory.Companion.TODAY
import com.stash.feature.listening.history.HistoryMessage
import com.stash.feature.listening.history.removeDayQuestion
import com.stash.feature.listening.history.text
import com.stash.feature.listening.recap.RecapDeck
import com.stash.feature.listening.recap.RecapOffer
import com.stash.feature.listening.recap.RecapPeriod
import com.stash.feature.listening.recap.RecapTitle
import com.stash.feature.listening.recap.RecapViewModel
import com.stash.feature.listening.recap.playsAndTime
import com.stash.feature.listening.stats.ListeningInsights
import com.stash.feature.listening.ui.CompactCount
import com.stash.feature.listening.ui.genrePercent
import com.stash.feature.listening.ui.listenTimeParts
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Test

/** The module's two string files say the same things, and its labels read well in Spanish. */
class ListeningStringsTest {

    private val en = StringFile.ENGLISH
    private val es = StringFile.SPANISH
    private val spanish = TestWords.spanish()

    // ── The two files ────────────────────────────────────────────────

    @Test fun `every text exists in both languages`() {
        assertThat(es.texts.keys).containsExactlyElementsIn(en.texts.keys)
        assertThat(es.plurals.keys).containsExactlyElementsIn(en.plurals.keys)
        assertThat(es.texts.values.filter { it.isBlank() }).isEmpty()
    }

    @Test fun `both languages have the same placeholders`() {
        for ((name, text) in en.texts) {
            assertWithMessage(name).that(placeholders(es.texts.getValue(name))).isEqualTo(placeholders(text))
        }
        for ((name, forms) in en.plurals) {
            for ((quantity, text) in es.plurals.getValue(name)) {
                // English has no "many": its "other" is the one to match.
                val expected = placeholders(forms[quantity] ?: forms.getValue("other"))
                assertWithMessage("$name, $quantity").that(placeholders(text)).isEqualTo(expected)
            }
        }
    }

    @Test fun `counts have the forms their language needs`() {
        for ((name, forms) in en.plurals) assertWithMessage(name).that(forms.keys).containsExactly("one", "other")
        for ((name, forms) in es.plurals) assertWithMessage(name).that(forms.keys).containsExactly("one", "many", "other")
    }

    @Test fun `each file names its language`() {
        assertThat(en.texts["listening_language"]).isEqualTo("en")
        assertThat(es.texts["listening_language"]).isEqualTo("es")
    }

    @Test fun `every date pattern can be read, in both languages`() {
        for (file in listOf(en, es)) {
            val patterns = file.texts.filterKeys { it.startsWith("listening_date_") }
            assertThat(patterns).hasSize(6)
            patterns.values.forEach { LocalDate.of(2026, 10, 11).format(DateTimeFormatter.ofPattern(it, Locale.US)) }
        }
    }

    private fun placeholders(text: String): Map<String, Int> =
        Regex("""%(?:\d+\$)?[sd]""").findAll(text).map { it.value }.groupingBy { it }.eachCount()

    // ── Spanish ──────────────────────────────────────────────────────

    private fun day(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day).toEpochDay()

    @Test fun `days put the day before the month, with a capital only where a title starts`() {
        val oct11 = day(2026, 10, 11)
        assertThat(ListeningLabels.dayTitle(TODAY, TODAY, spanish)).isEqualTo("Hoy")
        assertThat(ListeningLabels.dayTitle(TODAY - 1, TODAY, spanish)).isEqualTo("Ayer")
        assertThat(ListeningLabels.dayTitle(oct11, TODAY, spanish)).isEqualTo("Dom, 11 oct")
        assertThat(ListeningLabels.absoluteDay(oct11, TODAY, spanish)).isEqualTo("dom, 11 oct")
        assertThat(ListeningLabels.absoluteDay(day(2025, 10, 11), TODAY, spanish)).isEqualTo("sáb, 11 oct 2025")
        assertThat(ListeningLabels.rangeCaption(day(2026, 8, 19), TODAY, TODAY, spanish)).isEqualTo("19 ago – 18 oct")
        assertThat(ListeningLabels.date(oct11, spanish, R.string.listening_date_full)).isEqualTo("domingo, 11 de octubre")
        assertThat(ListeningLabels.date(oct11, spanish, R.string.listening_date_month)).isEqualTo("octubre de 2026")
    }

    @Test fun `counts and lengths use Spanish words and separators`() {
        assertThat(ListeningLabels.plays(1, spanish)).isEqualTo("1 reproducción")
        assertThat(ListeningLabels.plays(12, spanish)).isEqualTo("12 reproducciones")
        assertThat(ListeningLabels.playsShort(12, spanish)).isEqualTo("12 reprod.")
        assertThat(ListeningLabels.times(1, spanish)).isEqualTo("1 vez")
        assertThat(ListeningLabels.streak(5, spanish)).isEqualTo("5 días seguidos")
        assertThat(playsAndTime(7, 600_000, estimated = true, words = spanish)).isEqualTo("7 reproducciones · cerca de 10 min")
        val long = ListeningLabels.listenTime(12_345L * 3_600_000L + 5 * 60_000L, spanish)
        assertThat(long).isEqualTo("12.345 h 5 min")
        assertThat(listenTimeParts(long)).containsExactly("12.345" to "h", "5" to "min").inOrder()
        assertThat(genrePercent(0.344, spanish)).isEqualTo("34\u00A0%")
        assertThat(CompactCount.format(12_345, spanish)).isEqualTo("12,3K")
        assertThat(CompactCount.format(1_234_567, spanish)).isEqualTo("1,23M")
    }

    @Test fun `ages follow Última escucha`() {
        val now = TODAY * 86_400_000L + 12 * 3_600_000L
        fun ago(ms: Long) = ListeningLabels.ago(now - ms, now, spanish, ZoneOffset.UTC)
        assertThat(ago(20_000)).isEqualTo("hace un momento")
        assertThat(ago(5 * 60_000L)).isEqualTo("hace 5 min")
        assertThat(ago(86_400_000L)).isEqualTo("ayer")
        assertThat(ago(4 * 86_400_000L)).isEqualTo("hace 4 días")
    }

    @Test fun `the ranges and their comparisons are in Spanish`() {
        assertThat(ListeningInsights.topSongsLabel(ListeningRange.Days30, spanish)).isEqualTo("Top canciones · 30 días")
        assertThat(ListeningInsights.previousPhrase(ListeningRange.Days7, spanish)).isEqualTo("frente a la semana anterior")
    }

    @Test fun `history asks and says what left it`() {
        val oct11 = day(2026, 10, 11)
        assertThat(removeDayQuestion(TODAY, TODAY, spanish)).isEqualTo("¿Quitar lo de hoy de tu historial?")
        assertThat(removeDayQuestion(oct11, TODAY, spanish)).isEqualTo("¿Quitar el dom, 11 oct de tu historial?")
        assertThat(HistoryMessage.DayRemoved(TODAY - 1, TODAY).text(spanish)).isEqualTo("Lo de ayer ya no está en el historial")
        assertThat(HistoryMessage.DayRemoved(oct11, TODAY).text(spanish)).isEqualTo("El dom, 11 oct ya no está en el historial")
    }

    @Test fun `a recap is named and told in Spanish`() {
        val october = RecapPeriod.MonthOf(2026, 10)
        val week = RecapPeriod.WeekOf.of(LocalDate.of(2026, 10, 14))
        assertThat(RecapTitle(october, TODAY).text(spanish)).isEqualTo("Tu recap de octubre hasta hoy")
        assertThat(RecapTitle(october, TODAY).footer(spanish)).isEqualTo("Aincrad Music · octubre de 2026")
        assertThat(october.headline(spanish)).isEqualTo("Octubre")
        assertThat(week.title(TODAY + 1, spanish)).isEqualTo("Tu semana del 12 oct")
        assertThat(week.headline(spanish)).isEqualTo("Tu semana")
        assertThat(RecapViewModel.playlistName(october, spanish)).isEqualTo("Tu recap de octubre de 2026")
        assertThat(RecapDeck.translation(38 * 3_600_000L).text(spanish)).isEqualTo("Son 1,6 días de música.")
        assertThat(RecapDeck.translation(11 * 3_600_000L).text(spanish)).isEqualTo("Es lo que duran 6 películas.")
        val offer = RecapOffer(october, soFar = true, plays = 60, listenedMs = 11 * 3_600_000L, estimated = true, topSong = "Garden", art = null)
        assertThat(offer.subtitle(spanish)).isEqualTo("cerca de 11 h · N.º 1: Garden")
    }
}
