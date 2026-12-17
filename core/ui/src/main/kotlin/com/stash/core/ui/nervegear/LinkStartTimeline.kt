package com.stash.core.ui.nervegear

/**
 * How Link Start plays. [STANDARD] is DESIGN.md's 2–4 s mode; [CINEMATIC] its optional one, stage by stage on DESIGN.md's
 * table (22.55 s); [REDUCED] its short fade, for the system's "Remove animations".
 */
enum class LinkStartMode { STANDARD, CINEMATIC, REDUCED }

/**
 * DESIGN.md's stages, in the order they play. [SESSION], the language, local session and profile panels, belongs to
 * the cinematic mode only.
 */
enum class LinkStartStage { VISOR, WHITEOUT, PRISM, DIAGNOSTICS, SESSION, WELCOME, TUNNEL }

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

    // DESIGN.md's table: 0–4, 4–6, 6–9, 9–13, 13–18, 18–20 and 20–22.55 s.
    private val cinematic = chain(
        LinkStartStage.VISOR to 4_000L,
        LinkStartStage.WHITEOUT to 2_000L,
        LinkStartStage.PRISM to 3_000L,
        LinkStartStage.DIAGNOSTICS to 4_000L,
        LinkStartStage.SESSION to 5_000L,
        LinkStartStage.WELCOME to 2_000L,
        LinkStartStage.TUNNEL to 2_550L,
    )

    private val reduced = chain(LinkStartStage.WELCOME to 700L)

    fun spans(mode: LinkStartMode): List<LinkStartSpan> = when (mode) {
        LinkStartMode.STANDARD -> standard
        LinkStartMode.CINEMATIC -> cinematic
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
