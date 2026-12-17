package com.stash.core.ui.nervegear

/**
 * How Link Start plays. [STANDARD] is DESIGN.md's 2–4 s mode; [REDUCED] its short fade, for the system's
 * "Remove animations". The cinematic mode (the 22.55 s reference) is not built yet.
 */
enum class LinkStartMode { STANDARD, REDUCED }

/** DESIGN.md's stages, in the order they play. The language and profile stage belongs to the cinematic mode only. */
enum class LinkStartStage { VISOR, WHITEOUT, PRISM, DIAGNOSTICS, WELCOME, TUNNEL }

/** One stage's place on the timeline, in milliseconds from the start. */
data class LinkStartSpan(val stage: LinkStartStage, val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

/** Where the sequence is: its stage, and how far through that stage (0 to 1). */
data class LinkStartFrame(val stage: LinkStartStage, val progress: Float)

/** Link Start's timeline: plain numbers, so it is tested on the JVM. */
object LinkStartTimeline {
    private val standard = chain(
        LinkStartStage.VISOR to 500L,
        LinkStartStage.WHITEOUT to 400L,
        LinkStartStage.PRISM to 650L,
        LinkStartStage.DIAGNOSTICS to 650L,
        LinkStartStage.WELCOME to 600L,
        LinkStartStage.TUNNEL to 500L,
    )

    private val reduced = chain(LinkStartStage.WELCOME to 700L)

    fun spans(mode: LinkStartMode): List<LinkStartSpan> = when (mode) {
        LinkStartMode.STANDARD -> standard
        LinkStartMode.REDUCED -> reduced
    }

    fun totalMs(mode: LinkStartMode): Long = spans(mode).last().endMs

    /** The frame at [elapsedMs] from the start, or null once the sequence is over. Before the start reads as the start. */
    fun frameAt(mode: LinkStartMode, elapsedMs: Long): LinkStartFrame? {
        val at = elapsedMs.coerceAtLeast(0L)
        val span = spans(mode).firstOrNull { at < it.endMs } ?: return null
        return LinkStartFrame(span.stage, ((at - span.startMs).toFloat() / span.durationMs).coerceIn(0f, 1f))
    }

    /** The last frame, held while the overlay is taken away. */
    fun lastFrame(mode: LinkStartMode): LinkStartFrame = LinkStartFrame(spans(mode).last().stage, 1f)

    private fun chain(vararg lengths: Pair<LinkStartStage, Long>): List<LinkStartSpan> {
        var start = 0L
        return lengths.map { (stage, length) -> LinkStartSpan(stage, start, start + length).also { start += length } }
    }
}
