package com.stash.core.data.source

/**
 * An outside source the app asks about music, each with a switch of its own in Settings: ideas for mixes and radios, and
 * what songs, albums and artists are. Playing, downloading, syncing and lyrics have their own settings and aren't here.
 */
enum class OutsideSource(val key: String) {
    YOUTUBE_MUSIC("youtube_music"),
    LISTENBRAINZ("listenbrainz"),
    MUSICBRAINZ("musicbrainz"),
    COVER_ART_ARCHIVE("cover_art_archive"),
    WIKIPEDIA("wikipedia"),
    ;

    companion object {
        fun fromKey(key: String): OutsideSource? = entries.firstOrNull { it.key == key }
    }
}

/** What the listener chose: [localOnly] asks no source at all, whatever each switch says. */
data class SourceChoice(val localOnly: Boolean = false, val off: Set<OutsideSource> = emptySet()) {
    fun on(source: OutsideSource): Boolean = !localOnly && source !in off
}

/** Whether a source may be asked right now. */
fun interface SourceSwitches {
    suspend fun on(source: OutsideSource): Boolean

    companion object {
        /** Every source on: the default for classes built by hand in tests. */
        val AllOn = SourceSwitches { true }
    }
}
