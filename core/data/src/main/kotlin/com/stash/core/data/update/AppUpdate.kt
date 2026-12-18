package com.stash.core.data.update

import com.stash.core.data.sync.workers.UpdateCheckWorker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A newer Aincrad Music release with an APK to install: what the update sheet offers. */
data class AvailableUpdate(
    /** The release's tag ("v0.9.122"). */
    val tag: String,
    /** "0.9.122", for people. */
    val version: String,
    /** The release's APK (its `browser_download_url`). */
    val apkUrl: String,
    val sizeBytes: Long,
    /** The release notes as written (GitHub's Markdown body): [ReleaseNotes.parse] reads the user's part of them. */
    val notes: String,
) {
    /** The release's page on GitHub, for "Full notes on GitHub" and "Download from GitHub". */
    val pageUrl: String get() = AppUpdates.releasePage(tag)
}

/** Reading a GitHub release, and when to ask. Pure, so it can be tested off-device. */
object AppUpdates {

    /** Asked again this long after Later (owner decision 10-29: "ask again tomorrow"). */
    const val ASK_AGAIN_MS = 24L * 60 * 60 * 1000

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The update in one release's JSON: its tag, and its `.apk` asset. Null without a tag or an APK, for a draft, or for a
     * pre-release unless [allowPrerelease] (a debug build follows the test APKs, which are pre-releases). [allowFile]: a
     * debug build's test release may name a `file:` APK on the phone.
     */
    fun parseRelease(body: String, allowFile: Boolean = false, allowPrerelease: Boolean = false): AvailableUpdate? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if (root.bool("draft") || (root.bool("prerelease") && !allowPrerelease)) return null
        val tag = root.str("tag_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val apk = (root["assets"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .firstOrNull { a -> a.str("name")?.endsWith(".apk", ignoreCase = true) == true && a.str("browser_download_url")?.let { u -> u.startsWith("https://") || (allowFile && u.startsWith("file:")) } == true }
            ?: return null
        return AvailableUpdate(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            apkUrl = apk.str("browser_download_url")!!,
            sizeBytes = (apk["size"] as? JsonPrimitive)?.longOrNull ?: 0L,
            notes = root.str("body").orEmpty().replace("\r\n", "\n"),
        )
    }

    /**
     * Whether to show the sheet for [tag] by itself now: not skipped ([skippedTag], "Skip this version"), and never put off,
     * or Later was more than [ASK_AGAIN_MS] ago. A newer release than the one put off or skipped asks at once.
     */
    fun shouldPrompt(tag: String, laterTag: String?, laterAt: Long, now: Long, skippedTag: String? = null): Boolean =
        tag != skippedTag && (tag != laterTag || now - laterAt >= ASK_AGAIN_MS || now < laterAt)

    /** [tag]'s release page on GitHub. */
    fun releasePage(tag: String): String = "$RELEASES/tag/${tag.trim()}"

    /** The release page for every release, when the tag isn't known. Aincrad Music's own since 18 December 2026 (A.7). */
    const val RELEASES = "https://github.com/Luxew/Aincrad-music/releases"

    /** A test APK's tag: `v0.1.2-debug`, as Debug pre-release publishes it. */
    const val TEST_TAG_SUFFIX = "-debug"

    /**
     * The newest test release in a `GET /releases` list ([listBody]), as its own JSON for [parseRelease]: of the releases
     * that aren't drafts and whose tag ends in [TEST_TAG_SUFFIX], the one with the highest version. Null when there is
     * none, or the body isn't a list. GitHub's `releases/latest` skips pre-releases, so a debug build reads the list.
     */
    fun newestTestRelease(listBody: String): String? {
        val list = runCatching { json.parseToJsonElement(listBody) as? JsonArray }.getOrNull() ?: return null
        return list.mapNotNull { it as? JsonObject }
            .filter { !it.bool("draft") && it.str("tag_name")?.trim()?.endsWith(TEST_TAG_SUFFIX, ignoreCase = true) == true }
            .reduceOrNull { best, next ->
                if (UpdateCheckWorker.isNewerVersion(next.str("tag_name")!!.trim(), best.str("tag_name")!!.trim())) next else best
            }
            ?.toString()
    }

    /** "171 MB". */
    fun sizeLabel(bytes: Long): String = if (bytes <= 0) "" else "${(bytes + 500_000) / 1_000_000} MB"

    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull == "true"
}
