package com.stash.core.data.source

import com.stash.core.common.AppVersionProvider
import com.stash.core.common.source.SourceGate

internal object TestVersion : AppVersionProvider {
    override val versionName = "0.1.5"
    override val versionCode = 166
}

internal const val TEST_USER_AGENT = "AincradMusic/0.1.5 (https://github.com/Luxew/Aincrad-music)"

/** Keeps no answers. */
internal val NO_CACHE = SourceCache(null)

/** A gate that never waits, and pauses only after [failures] in a row. */
internal fun openGate(failures: Int = 100) = SourceGate("test", minIntervalMs = 0L, failuresToPause = failures)
