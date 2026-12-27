package com.stash.core.ui.selection

import com.google.common.truth.Truth.assertThat
import com.stash.core.ui.util.UiText
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A batch "Remove download" (up to a whole Select all) deleted every file with no confirmation,
 * one mis-tap from the confirmed Delete. These pin when the shared dialog appears and what it says.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoveDownloadsCopyTest {

    private fun UiText.read() = resolve(RuntimeEnvironment.getApplication().resources)

    @Test
    fun `more than one song needs confirming, one does not`() {
        assertThat(removeDownloadsNeedsConfirm(1)).isFalse()
        assertThat(removeDownloadsNeedsConfirm(2)).isTrue()
        assertThat(removeDownloadsNeedsConfirm(10_000)).isTrue()
    }

    @Test
    fun `title names the count`() {
        assertThat(removeDownloadsTitle(12).read()).isEqualTo("Remove 12 downloads?")
        assertThat(removeDownloadsTitle(1).read()).isEqualTo("Remove 1 download?")
    }

    @Test
    fun `body names the space freed only when sizes are known`() {
        assertThat(removeDownloadsBody(1_288_490_189L).read()).contains("(1.2 GB)")
        assertThat(removeDownloadsBody(0L).read()).doesNotContain("(")
        assertThat(removeDownloadsBody(0L).read()).contains("can still stream")
    }

    @Test
    @Config(qualifiers = "es-rES")
    fun `it asks in Spanish on a phone in Spanish`() {
        assertThat(removeDownloadsTitle(1).read()).isEqualTo("¿Quitar 1 descarga?")
        assertThat(removeDownloadsTitle(12).read()).isEqualTo("¿Quitar 12 descargas?")
        assertThat(removeDownloadsBody(1_288_490_189L).read()).startsWith("Sus archivos de audio (1.2 GB) se eliminarán")
        assertThat(removeDownloadsBody(0L).read()).startsWith("Sus archivos de audio se eliminarán")
    }

    @Test
    fun `bytes format over powers of 1024`() {
        assertThat(formatDownloadBytes(512L)).isEqualTo("512.0 B")
        assertThat(formatDownloadBytes(5L * 1024 * 1024)).isEqualTo("5.0 MB")
        assertThat(formatDownloadBytes(0L)).isEqualTo("0 B")
    }
}
