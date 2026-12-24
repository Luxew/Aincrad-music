package com.stash.core.data.prefs

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class PhoneCopyPreferenceTest {
    // One test: the store is a process-wide singleton, so a second one would see what this one wrote.
    @Test fun `copies are the original, and new downloads aren't copied, until the listener says so`() = runBlocking {
        val preference = PhoneCopyPreferencesManager(ApplicationProvider.getApplicationContext())
        assertThat(preference.format.first()).isEqualTo(PhoneCopyFormat.ORIGINAL)
        assertThat(preference.saveNewDownloads.first()).isFalse()
        assertThat(preference.notedLibrary()).isNull()

        preference.setFormat(PhoneCopyFormat.MP3)
        preference.setSaveNewDownloads(true)
        preference.setNotedLibrary(3)
        assertThat(preference.format.first()).isEqualTo(PhoneCopyFormat.MP3)
        assertThat(preference.saveNewDownloads.first()).isTrue()
        assertThat(preference.notedLibrary()).isEqualTo(3)

        preference.setFormat(PhoneCopyFormat.ORIGINAL)
        assertThat(preference.format.first()).isEqualTo(PhoneCopyFormat.ORIGINAL)
    }
}
