package com.stash.feature.settings

import com.google.common.truth.Truth.assertThat
import com.stash.feature.settings.components.SettingsKey
import org.junit.Test

/**
 * "Check for updates" is in the index the hub searches only while the build has a release channel ([searchableIndex]'s
 * `updates`): About hides the row without one (Aincrad Music has none yet), so a result must not lead to a row that
 * isn't there. Strings come from a fake lookup, as in [YourStashSearchTest].
 */
class CheckUpdatesSearchTest {

    private val index = settingsSearchIndex { id -> if (id == R.string.settings_check_updates) "Check for updates" else "zz$id" }

    @Test fun `the full index has the entry`() {
        assertThat(index.count { it.key == SettingsKey.CHECK_UPDATES }).isEqualTo(1)
    }

    @Test fun `without a release channel only Check for updates leaves the index`() {
        val off = searchableIndex(index, yourStash = true, updates = false)
        assertThat(off).containsExactlyElementsIn(index.filter { it.key != SettingsKey.CHECK_UPDATES }).inOrder()
        assertThat(searchSettings("check for updates", off) { it.name }).isEmpty()
    }

    @Test fun `with one, the index is whole`() {
        assertThat(searchableIndex(index, yourStash = true, updates = true)).isEqualTo(index)
    }
}
