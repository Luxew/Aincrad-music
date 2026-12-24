package com.stash.feature.settings.phone

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.data.download.phone.SaveToPhoneResult
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a tap on "Save to phone" says it did, in both languages it is written in. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PhoneMessageTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun said(copying: Int = 0, downloading: Int = 0, refused: Int = 0) =
        PhoneMessage.Saving(SaveToPhoneResult(copying, downloading, refused)).text(context)

    @Test @Config(qualifiers = "en") fun `in English`() {
        assertThat(said(copying = 1)).isEqualTo("Saving to Music/Aincrad Music.")
        assertThat(said(copying = 12)).isEqualTo("Saving 12 songs to Music/Aincrad Music.")
        assertThat(said(downloading = 1)).isEqualTo("It downloads first, then it's saved to your phone.")
        assertThat(said(copying = 2, refused = 1)).isEqualTo("Saving 2 songs to Music/Aincrad Music. The download couldn't be started.")
        assertThat(PhoneMessage.Removed.text(context)).isEqualTo("Removed from your phone. It's still in Aincrad Music.")
        assertThat(PhoneMessage.RemovedMany.text(context)).isEqualTo("Removed from your phone. The songs are still in Aincrad Music.")
        assertThat(PhoneMessage.Saving(SaveToPhoneResult(copying = 2), playlist = true).text(context))
            .isEqualTo("Saving 2 songs to Music/Aincrad Music. Songs you add to the playlist later are saved too.")
        // Nothing to say, nothing shown.
        assertThat(said()).isEmpty()
    }

    @Test @Config(qualifiers = "es-rES") fun `in Spanish`() {
        assertThat(said(copying = 1)).isEqualTo("Guardando en Music/Aincrad Music.")
        assertThat(said(copying = 12)).isEqualTo("Guardando 12 canciones en Music/Aincrad Music.")
        assertThat(said(downloading = 3)).isEqualTo("3 canciones se descargan primero y luego se guardan en el teléfono.")
        assertThat(PhoneMessage.RemovedMany.text(context)).isEqualTo("Quitadas del teléfono. Las canciones siguen en Aincrad Music.")
        assertThat(PhoneMessage.Saving(SaveToPhoneResult(copying = 2), playlist = true).text(context))
            .isEqualTo("Guardando 2 canciones en Music/Aincrad Music. Las canciones que añadas después a la playlist también se guardarán.")
    }
}
