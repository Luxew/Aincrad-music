package com.stash.app.startup

/**
 * Connections a cold start would open by itself, before the user asks for anything (Aincrad Music Foundation v0.1,
 * docs/FOUNDATION.md). Each stays off until the owner reviews it: who receives the request, under which terms and
 * what it reveals about the user. Turning one on is a change to [allowed], reviewed like any other.
 *
 * Only the tasks that reach a server with this build's defaults are listed. The rest of the start stays idle without
 * configuration the build does not carry: the Last.fm workers without an API key, the lossless relay and its add-on
 * index without a config URL, the web link without a linked browser. A user's own action (a search, a play, a
 * download, a sync) is not automatic and is not gated here.
 */
internal object AutomaticNetwork {

    enum class Task(val destination: String) {
        /** BotGuard boots in a WebView to mint proof-of-origin tokens before the first play. */
        YOUTUBE_PO_TOKENS("YouTube (BotGuard)"),

        /** A HEAD request so the first search skips the TLS handshake. */
        YOUTUBE_MUSIC_WARMUP("music.youtube.com"),

        /** Freshens yt-dlp to the nightly build and runs a throwaway YouTube extraction. */
        YTDLP_PREWARM("GitHub (yt-dlp) and YouTube"),

        /** The daily job that downloads a newer yt-dlp. */
        YTDLP_DAILY_UPDATE("GitHub (yt-dlp)"),

        /** Looks up a photo for every library artist that has none. */
        ARTIST_IMAGE_BACKFILL("music.youtube.com"),

        /** Checks followed shared mixes for changes. */
        SHARED_MIX_FOLLOW("Stash share service"),

        /** Looks for a newer Aincrad Music APK, on each start and once a day (UpdateCheckWorker). */
        UPDATE_CHECK("GitHub (Luxew/Aincrad-music releases)"),
    }

    /**
     * The tasks allowed to start on their own. The owner turned the YouTube and yt-dlp ones back on on 18 December
     * 2026 (AGENTS.md), and the same plan (A.7) points the update check at Aincrad Music's own releases. Followed
     * shared mixes stay off: they reach a Stash server, and Aincrad runs none.
     */
    val allowed: Set<Task> = setOf(
        Task.YOUTUBE_PO_TOKENS,
        Task.YOUTUBE_MUSIC_WARMUP,
        Task.YTDLP_PREWARM,
        Task.YTDLP_DAILY_UPDATE,
        Task.ARTIST_IMAGE_BACKFILL,
        Task.UPDATE_CHECK,
    )

    fun allows(task: Task): Boolean = task in allowed

    /** What a start leaves out, for the startup log. */
    fun denied(): List<Task> = Task.entries.filterNot { allows(it) }
}
