package com.stash.core.data.prefs

import com.stash.core.model.AlbumColourMode
import com.stash.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction for reading and writing the user's light/dark theme preference.
 *
 * Lives in `:core:data` so feature modules can inject it without depending on
 * a concrete preferences implementation. The DataStore-backed implementation
 * is [com.stash.core.data.prefs.ThemePreferencesManager] and is bound via Hilt.
 */
interface ThemePreference {

    /** Emits the current [ThemeMode], defaulting to [ThemeMode.SYSTEM]. */
    val themeMode: Flow<ThemeMode>

    /** Persists the selected [mode] for the next app session and beyond. */
    suspend fun setThemeMode(mode: ThemeMode)

    /**
     * Emits whether dark theme should use pure-black (AMOLED) backgrounds.
     * Dormant while the effective theme is light. Defaults to false.
     */
    val amoledDark: Flow<Boolean>

    /** Persists the pure-black dark preference. */
    suspend fun setAmoledDark(enabled: Boolean)

    /**
     * Settings › Appearance › Album colours: whether the app wears the playing song's colours
     * ([AlbumColourMode.FOLLOW_SONG], the default) or stays neutral.
     */
    val albumColours: Flow<AlbumColourMode>

    /** Persists the Album colours choice. */
    suspend fun setAlbumColours(mode: AlbumColourMode)

    /**
     * Settings › Appearance › Display size: the app-wide UI scale the user chose, on the
     * [com.stash.core.model.UiScale] grid, default 1.0. A small window may lay out at less (see
     * [com.stash.core.model.UiScale.maxFor]).
     */
    val uiScale: Flow<Float>

    /**
     * The same, read synchronously: the scale the open activity was laid out with, before any
     * per-window cap. Lets a screen show the right value on its first frame instead of 1.0
     * until the DataStore read lands.
     */
    val uiScaleNow: Float

    /** Persists the UI scale, clamped to the range and snapped to the 0.05 grid. */
    suspend fun setUiScale(scale: Float)

    /**
     * Settings › Appearance › Menu names: whether the NerveGear menu shows its fantasy names (Status, Inventory,
     * Explore, Skills, Party, System), the default, or conventional ones in the app's language (owner's decision,
     * 17 December 2026).
     */
    val fantasyMenuNames: Flow<Boolean>

    /** Persists the Menu names choice. */
    suspend fun setFantasyMenuNames(enabled: Boolean)

    /**
     * Settings › Appearance › Link Start: whether a cold launch from the launcher plays the intro, and which one
     * ([LinkStartSetting]). The standard one unless changed. "Remove animations" still shortens it to a fade.
     */
    val linkStart: Flow<LinkStartSetting>

    /** Persists the Link Start choice. */
    suspend fun setLinkStart(setting: LinkStartSetting)

    /**
     * Settings › Appearance › Menu position: the NerveGear menu as a column beside the page, the default (docs/DESIGN.md),
     * or as a bar along the bottom under the mini player (owner, 17 December 2026).
     */
    val menuPosition: Flow<MenuPosition>

    /** Persists the Menu position choice. */
    suspend fun setMenuPosition(position: MenuPosition)
}

/**
 * How Link Start plays at a cold launch (docs/DESIGN.md): [OFF], the [STANDARD] 2–4 s sequence, or the
 * [CINEMATIC] one of about 22.5 s. Skip is always there.
 */
enum class LinkStartSetting { OFF, STANDARD, CINEMATIC }

/** Where the NerveGear menu sits: [SIDE], a column beside the page, or [BOTTOM], a bar under the mini player. */
enum class MenuPosition { SIDE, BOTTOM }
