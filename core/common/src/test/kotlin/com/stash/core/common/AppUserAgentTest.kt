package com.stash.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppUserAgentTest {
    @Test fun `it names the app, its version and its public page`() {
        val version = object : AppVersionProvider {
            override val versionName = "0.1.5"
            override val versionCode = 166
        }
        assertThat(version.catalogueUserAgent()).isEqualTo("AincradMusic/0.1.5 (https://github.com/Luxew/Aincrad-music)")
    }
}
