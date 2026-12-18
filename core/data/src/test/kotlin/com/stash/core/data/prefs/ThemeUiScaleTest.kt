package com.stash.core.data.prefs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.stash.core.model.AlbumColourMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Appearance › Display size: what the store and the launch snapshot hold. */
@RunWith(RobolectricTestRunner::class)
class ThemeUiScaleTest {
    private lateinit var context: Context
    private lateinit var preference: ThemePreferencesManager

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(ThemeSnapshot.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        preference = ThemePreferencesManager(context)
    }

    @After fun tearDown() {
        // The preferencesDataStore delegate is one instance per process: put the default back
        // for whichever test runs next.
        runBlocking { preference.setUiScale(1f) }
    }

    @Test fun `the store snaps what it is given to the grid and range`() = runTest {
        assertEquals(1f, preference.uiScale.first())

        preference.setUiScale(1.27f)
        assertEquals(1.25f, preference.uiScale.first())

        preference.setUiScale(0.8f) // the floor before 0.85
        assertEquals(0.85f, preference.uiScale.first())

        preference.setUiScale(9f)
        assertEquals(1.6f, preference.uiScale.first())
    }

    @Test fun `pure black is off until someone turns it on, so Black Swordsman shows`() = runTest {
        assertEquals(false, preference.amoledDark.first())
    }

    @Test fun `the synchronous read is the launch snapshot, defaulting to 1`() {
        assertEquals(1f, preference.uiScaleNow)

        ThemeSnapshot.writeUiScale(context, 1.3f)
        assertEquals(1.3f, preference.uiScaleNow)
    }

    @Test fun `a corrupt snapshot reads as a usable scale`() {
        context.getSharedPreferences(ThemeSnapshot.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("ui_scale", Float.NaN).commit()
        assertEquals(1f, ThemeSnapshot.readUiScale(context))

        context.getSharedPreferences(ThemeSnapshot.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("ui_scale", 0.2f).commit()
        assertEquals(0.85f, ThemeSnapshot.readUiScale(context))
    }

    @Test fun `album colours follow the song until someone picks Neutral (D9)`() = runTest {
        assertEquals(AlbumColourMode.FOLLOW_SONG, preference.albumColours.first())
        preference.setAlbumColours(AlbumColourMode.NEUTRAL)
        assertEquals(AlbumColourMode.NEUTRAL, preference.albumColours.first())
        // Put the default back for whichever test runs next (one DataStore per process).
        preference.setAlbumColours(AlbumColourMode.FOLLOW_SONG)
        assertEquals(AlbumColourMode.FOLLOW_SONG, preference.albumColours.first())
    }

    @Test fun `Link Start is the standard intro until someone picks another`() = runTest {
        assertEquals(LinkStartSetting.STANDARD, preference.linkStart.first())
        preference.setLinkStart(LinkStartSetting.CINEMATIC)
        assertEquals(LinkStartSetting.CINEMATIC, preference.linkStart.first())
        preference.setLinkStart(LinkStartSetting.OFF)
        assertEquals(LinkStartSetting.OFF, preference.linkStart.first())
        // Put the default back for whichever test runs next (one DataStore per process).
        preference.setLinkStart(LinkStartSetting.STANDARD)
        assertEquals(LinkStartSetting.STANDARD, preference.linkStart.first())
    }

    @Test fun `a missing or unknown Link Start value reads as the standard intro`() {
        assertEquals(LinkStartSetting.STANDARD, linkStartSettingOf(null))
        assertEquals(LinkStartSetting.STANDARD, linkStartSettingOf("LONG"))
        assertEquals(LinkStartSetting.OFF, linkStartSettingOf("OFF"))
        assertEquals(LinkStartSetting.CINEMATIC, linkStartSettingOf("CINEMATIC"))
    }

    @Test fun `the menu sits beside the page until someone moves it to the bottom`() = runTest {
        assertEquals(MenuPosition.SIDE, preference.menuPosition.first())
        preference.setMenuPosition(MenuPosition.BOTTOM)
        assertEquals(MenuPosition.BOTTOM, preference.menuPosition.first())
        // Put the default back for whichever test runs next (one DataStore per process).
        preference.setMenuPosition(MenuPosition.SIDE)
        assertEquals(MenuPosition.SIDE, preference.menuPosition.first())
    }

    @Test fun `a missing or unknown menu position reads as beside the page`() {
        assertEquals(MenuPosition.SIDE, menuPositionOf(null))
        assertEquals(MenuPosition.SIDE, menuPositionOf("TOP"))
        assertEquals(MenuPosition.SIDE, menuPositionOf("bottom"))
        assertEquals(MenuPosition.BOTTOM, menuPositionOf("BOTTOM"))
    }
}
