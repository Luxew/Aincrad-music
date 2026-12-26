package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class MixKeyTest {

    private val wednesday = LocalDate.of(2026, 12, 23)

    @Test fun `a key is read back from its text and from its playlist`() {
        val keys = listOf(MixKey(MixKind.WEEKLY), MixKey(MixKind.DISCOVER), MixKey(MixKind.MY_TASTE), MixKey(MixKind.GENRE, "drum: and bass"))
        for (key in keys) {
            assertThat(MixKey.parse(key.toString())).isEqualTo(key)
            assertThat(MixKey.ofPlaylist(key.sourceId)).isEqualTo(key)
        }
        assertThat(keys.map { it.sourceId }).containsNoDuplicates()
    }

    @Test fun `other playlists are no mix, nor is a key that says too little or too much`() {
        for (id in listOf("", "stash_mix_1", "smart_mix_", "smart_mix_genre", "smart_mix_genre:", "smart_mix_weekly:rock", "smart_mix_other")) {
            assertThat(MixKey.ofPlaylist(id)).isNull()
        }
        assertThrows(IllegalArgumentException::class.java) { MixKey(MixKind.GENRE) }
        assertThrows(IllegalArgumentException::class.java) { MixKey(MixKind.WEEKLY, "rock") }
    }

    @Test fun `each has its name`() {
        assertThat(MixKey(MixKind.WEEKLY).name).isEqualTo("Weekly Mix")
        assertThat(MixKey(MixKind.MY_TASTE).name).isEqualTo("My Taste")
        assertThat(MixKey(MixKind.GENRE, "shoegaze").name).isEqualTo("Shoegaze Mix")
    }

    @Test fun `Discover Mix is made every day`() {
        assertThat(MixKind.DISCOVER.isDue(null, wednesday)).isTrue()
        assertThat(MixKind.DISCOVER.isDue(wednesday, wednesday)).isFalse()
        assertThat(MixKind.DISCOVER.isDue(wednesday.minusDays(1), wednesday)).isTrue()
    }

    @Test fun `the others are made in a new week, which starts on Monday`() {
        for (kind in listOf(MixKind.WEEKLY, MixKind.MY_TASTE, MixKind.GENRE)) {
            assertThat(kind.isDue(null, wednesday)).isTrue()
            assertThat(kind.isDue(LocalDate.of(2026, 12, 21), wednesday)).isFalse() // Monday
            assertThat(kind.isDue(LocalDate.of(2026, 12, 20), wednesday)).isTrue() // Sunday
            assertThat(kind.isDue(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3))).isFalse() // one week in two years
        }
    }
}
