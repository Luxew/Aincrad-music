package com.stash.core.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatesTest {

    private fun release(extra: String = "", assets: String = APK) =
        """{"tag_name":"v0.9.122","name":"Stash 0.9.122","draft":false,"prerelease":false$extra,
           "body":"## What's new\r\n- **Paste links** from [Spotify](https://x)\r\n\r\n\r\n\r\n- Sync tab","assets":[$assets]}"""

    @Test
    fun `a release gives its tag, apk, size, notes as written and its page`() {
        val u = AppUpdates.parseRelease(release())!!
        assertEquals("v0.9.122", u.tag)
        assertEquals("0.9.122", u.version)
        assertEquals("https://github.com/rawnaldclark/Stash/releases/download/v0.9.122/Stash.apk", u.apkUrl)
        assertEquals(171_411_798L, u.sizeBytes)
        // As written, line ends made plain: ReleaseNotes reads them for the sheet.
        assertEquals("## What's new\n- **Paste links** from [Spotify](https://x)\n\n\n\n- Sync tab", u.notes)
        assertEquals("https://github.com/Luxew/Aincrad-music/releases/tag/v0.9.122", u.pageUrl)
    }

    @Test
    fun `no apk, a draft or a pre-release is no update`() {
        assertNull(AppUpdates.parseRelease(release(assets = """{"name":"notes.txt","browser_download_url":"https://x/notes.txt"}""")))
        assertNull(AppUpdates.parseRelease(release(extra = ""","draft":true""").replace("\"draft\":false,", "")))
        assertNull(AppUpdates.parseRelease("""{"tag_name":"v1","prerelease":true,"assets":[$APK]}"""))
        assertNull(AppUpdates.parseRelease("not json"))
    }

    @Test
    fun `a debug build takes a pre-release, never a draft`() {
        val u = AppUpdates.parseRelease(TEST_RELEASE_012, allowPrerelease = true)!!
        assertEquals("v0.1.2-debug", u.tag)
        assertEquals("https://github.com/Luxew/Aincrad-music/releases/download/v0.1.2-debug/aincrad-music-v0.1.2-debug.apk", u.apkUrl)
        assertEquals("https://github.com/Luxew/Aincrad-music/releases/tag/v0.1.2-debug", u.pageUrl)
        assertNull(AppUpdates.parseRelease(TEST_RELEASE_012.replace("\"draft\":false", "\"draft\":true"), allowPrerelease = true))
    }

    @Test
    fun `the newest test release is the highest -debug version, whatever order GitHub lists them in`() {
        val release = """{"tag_name":"v0.2.0","draft":false,"prerelease":false,"assets":[$APK]}"""
        val draft = test("v0.9.0-debug").replace("\"draft\":false", "\"draft\":true")
        val list = "[${test("v0.1.9-debug")},$TEST_RELEASE_012,$release,$draft,${test("v0.1.10-debug")},${test("v0.1.1-debug")}]"

        val newest = AppUpdates.newestTestRelease(list)!!

        // 0.1.10 is above 0.1.9: numbers, not text. A release proper and a draft are not test APKs.
        assertEquals("v0.1.10-debug", AppUpdates.parseRelease(newest, allowPrerelease = true)!!.tag)
    }

    @Test
    fun `no test release, or no list, gives nothing`() {
        assertNull(AppUpdates.newestTestRelease("[]"))
        assertNull(AppUpdates.newestTestRelease("""[{"tag_name":"v0.2.0","draft":false,"prerelease":false,"assets":[$APK]}]"""))
        assertNull(AppUpdates.newestTestRelease("""{"message":"Not Found"}"""))
        assertNull(AppUpdates.newestTestRelease("not json"))
    }

    @Test
    fun `the R8 mapping beside the apk is never taken for the update`() {
        // release.yml attaches mapping-<tag>.txt.gz to each release; whichever order GitHub lists them in, the APK wins.
        val mapping = """{"name":"mapping-v0.9.122.txt.gz","size":13135857,
            "browser_download_url":"https://github.com/rawnaldclark/Stash/releases/download/v0.9.122/mapping-v0.9.122.txt.gz"}"""
        for (assets in listOf("$mapping,$APK", "$APK,$mapping")) {
            val u = AppUpdates.parseRelease(release(assets = assets))!!
            assertEquals("https://github.com/rawnaldclark/Stash/releases/download/v0.9.122/Stash.apk", u.apkUrl)
            assertEquals(171_411_798L, u.sizeBytes)
        }
        // A release whose APK upload failed is no update, not the mapping.
        assertNull(AppUpdates.parseRelease(release(assets = mapping)))
    }

    @Test
    fun `later asks again a day on, and a newer release at once`() {
        val day = AppUpdates.ASK_AGAIN_MS
        assertTrue(AppUpdates.shouldPrompt("v2", laterTag = null, laterAt = 0, now = 10))
        assertFalse(AppUpdates.shouldPrompt("v2", laterTag = "v2", laterAt = 1_000, now = 1_000 + day - 1))
        assertTrue(AppUpdates.shouldPrompt("v2", laterTag = "v2", laterAt = 1_000, now = 1_000 + day))
        assertTrue(AppUpdates.shouldPrompt("v3", laterTag = "v2", laterAt = 1_000, now = 1_001))
        // A clock set back: ask rather than stay quiet for good.
        assertTrue(AppUpdates.shouldPrompt("v2", laterTag = "v2", laterAt = 5_000, now = 1_000))
    }

    @Test
    fun `a skipped release never asks by itself, and the next one does`() {
        val day = AppUpdates.ASK_AGAIN_MS
        assertFalse(AppUpdates.shouldPrompt("v2", laterTag = null, laterAt = 0, now = 10, skippedTag = "v2"))
        assertFalse(AppUpdates.shouldPrompt("v2", laterTag = "v2", laterAt = 0, now = 10 * day, skippedTag = "v2"))
        assertTrue(AppUpdates.shouldPrompt("v3", laterTag = null, laterAt = 0, now = 10, skippedTag = "v2"))
    }

    @Test
    fun `size in megabytes`() {
        assertEquals("171 MB", AppUpdates.sizeLabel(171_411_798))
        assertEquals("", AppUpdates.sizeLabel(0))
    }

    private companion object {
        const val APK = """{"name":"Stash.apk","size":171411798,
            "browser_download_url":"https://github.com/rawnaldclark/Stash/releases/download/v0.9.122/Stash.apk"}"""

        /** A test APK as Debug pre-release publishes it. */
        fun test(tag: String) = """{"tag_name":"$tag","draft":false,"prerelease":true,"assets":[
            {"name":"aincrad-music-$tag.apk","size":191340167,
             "browser_download_url":"https://github.com/Luxew/Aincrad-music/releases/download/$tag/aincrad-music-$tag.apk"}]}"""

        val TEST_RELEASE_012 = test("v0.1.2-debug")
    }
}
