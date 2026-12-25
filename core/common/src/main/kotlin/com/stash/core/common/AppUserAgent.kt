package com.stash.core.common

/**
 * How Aincrad Music names itself to the open catalogues it asks (MusicBrainz, the Cover Art Archive, Discogs,
 * LRCLIB, and the cover searches of Your record): the app, its version and where to reach its maintainers, as
 * MusicBrainz's rate limiting page asks. Nothing about the listener.
 */
fun AppVersionProvider.catalogueUserAgent(): String = "AincradMusic/$versionName ($PROJECT_PAGE)"

private const val PROJECT_PAGE = "https://github.com/Luxew/Aincrad-music"
