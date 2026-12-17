package com.stash.core.ui.nervegear

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LinkStartTimelineTest {
    private val standardTotal = LinkStartTimeline.totalMs(LinkStartMode.STANDARD)

    @Test fun `the standard sequence plays every stage in order, back to back, within DESIGN's 2 to 4 seconds`() {
        val spans = LinkStartTimeline.spans(LinkStartMode.STANDARD)
        assertThat(spans.map { it.stage }).containsExactly(
            LinkStartStage.VISOR,
            LinkStartStage.WHITEOUT,
            LinkStartStage.PRISM,
            LinkStartStage.DIAGNOSTICS,
            LinkStartStage.WELCOME,
            LinkStartStage.TUNNEL,
        ).inOrder()
        assertThat(spans.first().startMs).isEqualTo(0L)
        spans.zipWithNext { a, b -> assertThat(b.startMs).isEqualTo(a.endMs) }
        assertThat(spans.all { it.durationMs > 0 }).isTrue()
        assertThat(standardTotal).isAtLeast(2_000L)
        assertThat(standardTotal).isAtMost(4_000L)
    }

    @Test fun `reduced motion is one short fade with no prism, rings or tunnel`() {
        val spans = LinkStartTimeline.spans(LinkStartMode.REDUCED)
        assertThat(spans.map { it.stage }).containsExactly(LinkStartStage.WELCOME)
        assertThat(LinkStartTimeline.totalMs(LinkStartMode.REDUCED)).isAtMost(1_000L)
    }

    @Test fun `a frame names its stage and how far through it, and there is none once it is over`() {
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, 0L)).isEqualTo(LinkStartFrame(LinkStartStage.VISOR, 0f))
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, 250L)).isEqualTo(LinkStartFrame(LinkStartStage.VISOR, 0.5f))
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, 500L)).isEqualTo(LinkStartFrame(LinkStartStage.WHITEOUT, 0f))
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, -40L)).isEqualTo(LinkStartFrame(LinkStartStage.VISOR, 0f))
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, standardTotal - 1)?.stage).isEqualTo(LinkStartStage.TUNNEL)
        assertThat(LinkStartTimeline.frameAt(LinkStartMode.STANDARD, standardTotal)).isNull()
        assertThat(LinkStartTimeline.lastFrame(LinkStartMode.STANDARD)).isEqualTo(LinkStartFrame(LinkStartStage.TUNNEL, 1f))
    }

    @Test fun `the overlay stays whole until its last quarter second, then fades to show the app`() {
        assertThat(linkStartOverlayAlpha(LinkStartMode.STANDARD, 0L)).isEqualTo(1f)
        assertThat(linkStartOverlayAlpha(LinkStartMode.STANDARD, standardTotal - 250L)).isEqualTo(1f)
        assertThat(linkStartOverlayAlpha(LinkStartMode.STANDARD, standardTotal - 125L)).isWithin(1e-4f).of(0.5f)
        assertThat(linkStartOverlayAlpha(LinkStartMode.STANDARD, standardTotal)).isEqualTo(0f)
    }

    @Test fun `the title shows on the visor and the welcome only, and never claims a check passed`() {
        val prismMiddle = LinkStartTimeline.spans(LinkStartMode.STANDARD).first { it.stage == LinkStartStage.PRISM }
            .let { (it.startMs + it.endMs) / 2 }
        assertThat(linkStartTitleAlpha(LinkStartMode.STANDARD, prismMiddle)).isEqualTo(0f)
        assertThat(linkStartTitleAlpha(LinkStartMode.STANDARD, 499L)).isGreaterThan(0.9f)
        assertThat(linkStartTitleAlpha(LinkStartMode.STANDARD, standardTotal)).isEqualTo(0f)
        val words = LinkStartStage.entries.map { linkStartTitle(LinkStartMode.STANDARD, it) } +
            linkStartTitle(LinkStartMode.REDUCED, LinkStartStage.WELCOME)
        assertThat(words).containsAtLeast("LINK START", "WELCOME TO AINCRAD MUSIC", "AINCRAD MUSIC")
        assertThat(words.none { it.contains("OK") }).isTrue()
    }
}
