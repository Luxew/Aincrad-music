package com.stash.feature.settings

import com.stash.feature.settings.components.SettingsKey

/**
 * Aincrad Music, block C.1 (20 December 2026): Settings leaves out what only works with Stash's own products or for
 * Stash's own project, so no row leads nowhere:
 * - the Support card (Stash's donations, goal and GitHub star) at the top of Settings;
 * - Library & Storage › "Export for / Import from Stash on the web" (Stash's web player);
 * - Library & Storage › "Send to computer" (Stash for desktop);
 * - the search hits for those and for Lossless sources' supporter offer.
 *
 * About keeps the credit to Stash and the GPL (its "Based on Stash" row). The code behind these rows stays, off, until
 * phase 5 removes it with the rest of Stash's social and server pieces.
 */
internal object StashCompanions {
    /** Off in Aincrad Music. */
    const val SHOWN = false

    /** Search hits that only lead to the rows above. */
    val SEARCH_KEYS: Set<SettingsKey> = setOf(SettingsKey.SEND_TO_COMPUTER, SettingsKey.SUPPORTER_OFFER)
}
