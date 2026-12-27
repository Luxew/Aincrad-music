package com.stash.feature.nowplaying

import android.content.res.Resources
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What TalkBack reads where the player builds a sentence: the "Up next" line and the sleep timer, in both languages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerSpokenTextTest {

    private fun min(m: Long) = m * 60_000L
    private fun sec(s: Long) = s * 1_000L

    private val res: Resources get() = RuntimeEnvironment.getApplication().resources

    @Test fun `the Up next line names the song and where a tap goes`() {
        assertEquals(
            "Up next: Two by Metro Boomin. Opens the queue.",
            upNextDescription(res, UpNextPeek.Song("Two", "Metro Boomin"), inRoom = false),
        )
        assertEquals("Up next: Two. Opens the session.", upNextDescription(res, UpNextPeek.Song("Two", ""), inRoom = true))
        assertEquals("Up next: repeating this song. Opens the queue.", upNextDescription(res, UpNextPeek.SameSongAgain, inRoom = false))
    }

    @Test @Config(qualifiers = "es-rES") fun `the Up next line in Spanish`() {
        assertEquals(
            "A continuación: Two, de Metro Boomin. Abre la cola.",
            upNextDescription(res, UpNextPeek.Song("Two", "Metro Boomin"), inRoom = false),
        )
        assertEquals("A continuación: otra vez esta canción. Abre la cola.", upNextDescription(res, UpNextPeek.SameSongAgain, inRoom = false))
    }

    @Test fun `the sleep timer says words, not a time of day`() {
        assertEquals("23 minutes", sleepTimerSpoken(res, min(22) + sec(1)))
        assertEquals("1 hour 5 minutes", sleepTimerSpoken(res, min(65)))
        assertEquals("2 hours", sleepTimerSpoken(res, min(120)))
        assertEquals("45 seconds", sleepTimerSpoken(res, sec(45)))
        assertEquals("1 minute", sleepTimerSpoken(res, min(1), withSeconds = true))
        assertEquals("22 minutes 41 seconds", sleepTimerSpoken(res, min(22) + sec(41), withSeconds = true))
        assertEquals("1 hour 1 second", sleepTimerSpoken(res, min(60) + sec(1), withSeconds = true))
        assertEquals("0 seconds", sleepTimerSpoken(res, 0, withSeconds = true))
    }

    @Test @Config(qualifiers = "es-rMX") fun `the sleep timer in Spanish`() {
        assertEquals("23 minutos", sleepTimerSpoken(res, min(22) + sec(1)))
        assertEquals("1 hora 5 minutos", sleepTimerSpoken(res, min(65)))
        assertEquals("1 minuto", sleepTimerSpoken(res, min(1), withSeconds = true))
        assertEquals("1 hora 1 segundo", sleepTimerSpoken(res, min(60) + sec(1), withSeconds = true))
    }
}
