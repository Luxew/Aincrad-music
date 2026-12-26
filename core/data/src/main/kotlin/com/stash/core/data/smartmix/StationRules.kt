package com.stash.core.data.smartmix

/** How a mix that is kept bends a station: what [SmartRadioEngine] does by itself is right for a radio. */
class StationRules(
    /** The dice; without them, the ones of the day. */
    val dice: Long? = null,
    val weights: MixWeights = MixWeights(),
    /** Whether the songs it starts from play even when they were heard lately. The first one always does. */
    val replaysSeeds: Boolean = false,
    /** One place in this many is the seeds'; without it, a radio's share, which is less as it goes on. */
    val seedEvery: Int? = null,
    /** How many of the songs that aren't the seeds' are the listener's own; without it, what "How far from it" says. */
    val ownShare: Double? = null,
    /** Which of the listener's songs may enter. */
    val takes: (LibrarySong, LibraryMarks) -> Boolean = { _, _ -> true },
)
