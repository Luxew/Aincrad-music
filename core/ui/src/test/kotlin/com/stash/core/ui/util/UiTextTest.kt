package com.stash.core.ui.util

import com.google.common.truth.Truth.assertThat
import com.stash.core.ui.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A text a ViewModel names is written by the screen, in the screen's language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiTextTest {

    private fun UiText.read() = resolve(RuntimeEnvironment.getApplication().resources)

    @Test fun `it fills its placeholders`() {
        assertThat(uiText(R.string.cd_play).read()).isEqualTo("Play")
        assertThat(uiText(R.string.cd_play_named, "Discovery").read()).isEqualTo("Play Discovery")
    }

    @Test @Config(qualifiers = "es-rES") fun `it follows the language, inside its arguments too`() {
        assertThat(uiText(R.string.cd_play_named, "Discovery").read()).isEqualTo("Reproducir Discovery")
        assertThat(uiText(R.string.cd_play_named, uiText(R.string.cd_song_art, "Discovery")).read())
            .isEqualTo("Reproducir Portada de Discovery")
    }

    @Test fun `a plural is written in the form of its count, which fills its placeholder`() {
        assertThat(uiPlural(R.plurals.votes, 1).read()).isEqualTo("1 vote")
        assertThat(uiPlural(R.plurals.votes, 3).read()).isEqualTo("3 votes")
    }

    @Test fun `a text already written is shown as it is, percent signs included`() {
        assertThat(writtenText("100% Discovery").read()).isEqualTo("100% Discovery")
        assertThat(uiText(R.string.cd_play_named, writtenText("Discovery")).read()).isEqualTo("Play Discovery")
    }

    @Test fun `two of the same text are equal, so a test can say which one was sent`() {
        assertThat(uiText(R.string.cd_play_named, "Discovery")).isEqualTo(uiText(R.string.cd_play_named, "Discovery"))
        assertThat(uiText(R.string.cd_play_named, "Discovery")).isNotEqualTo(uiText(R.string.cd_play_named, "Homework"))
    }
}
