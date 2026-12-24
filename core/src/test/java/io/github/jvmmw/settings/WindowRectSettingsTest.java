package io.github.jvmmw.settings;

import io.github.jvmmw.settings.WindowRectSettings.Window;
import io.github.jvmmw.settings.WindowRectSettings.WindowRect;
import io.github.jvmmw.settings.WindowRectSettings.WindowSettings;
import io.github.sosgames.engine.ui.UiScale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * WindowRectSettings hand-computed cases from OpenMW @ f4bec41:
 * defaults from files/settings-default.cfg [Windows] :692+,
 * factories mwgui/settings.cpp:7-309, rect pick
 * windowmanagerimp.cpp:1928, toggle :1959, save :1980-1985.
 */
class WindowRectSettingsTest {
    @TempDir
    Path tempDir;

    private static SettingsStore newStore() {
        return new SettingsStore(SettingsCatalog.slice1());
    }

    private static WindowSettings statsDefaults() {
        return new WindowSettings(
                new WindowRect(0.015f, 0.015f, 0.4275f, 0.45f),
                new WindowRect(0.255f, 0.275f, 0.4275f, 0.45f),
                false);
    }

    // a. Empty store: load(STATS) == cfg defaults (stats x/y/w/h
    // 0.015/0.015/0.4275/0.45, cfg :698-701; maximized :702-705;
    // maximized=false :708). Same values as today's hardcoded
    // CharacterScreen fractions. Null store pins defaults-only mode.
    @Test
    void emptyStoreLoadsCfgDefaults() {
        SettingsStore store = newStore();
        assertEquals(statsDefaults(), WindowRectSettings.load(store, Window.STATS));
        assertEquals(statsDefaults(), WindowRectSettings.load(null, Window.STATS));
        assertFalse(WindowRectSettings.loadPin(null, Window.STATS));
        assertEquals("inventory container", Window.INVENTORY_CONTAINER.keyPrefix());
        assertTrue(Window.STATS.pinnable());
        assertFalse(Window.COMPANION.pinnable());
    }

    // b. User override wins per key: "stats x"=0.25 (Float.toString
    // "0.25" -> parseFloat 0.25f); y/w/h and maximized rect default.
    @Test
    void userOverrideWinsPerKey() {
        SettingsStore store = newStore();
        store.setFloat("stats x", "Windows", 0.25f);
        WindowSettings loaded = WindowRectSettings.load(store, Window.STATS);
        assertEquals(0.25f, loaded.regular().x());
        assertEquals(0.015f, loaded.regular().y());
        assertEquals(0.4275f, loaded.regular().w());
        assertEquals(0.45f, loaded.regular().h());
        assertEquals(statsDefaults().maximized(), loaded.maximized());
        assertFalse(loaded.isMaximized());
    }

    // c. saveRegular writes regular x/y/w/h then maximized=false
    // (windowmanagerimp.cpp:1980-1985); pre-set maximized x=0.111
    // stays untouched. Float.toString: 0.25/0.5/0.4/0.3/0.111.
    @Test
    void saveRegularWritesRectAndClearsMaximized() {
        SettingsStore store = newStore();
        store.setBool("stats maximized", "Windows", true);
        store.setFloat("stats maximized x", "Windows", 0.111f);
        WindowRectSettings.saveRegular(store, Window.STATS,
                new WindowRect(0.25f, 0.5f, 0.4f, 0.3f));
        assertEquals("0.25", store.getUserString("stats x", "Windows"));
        assertEquals("0.5", store.getUserString("stats y", "Windows"));
        assertEquals("0.4", store.getUserString("stats w", "Windows"));
        assertEquals("0.3", store.getUserString("stats h", "Windows"));
        assertEquals("false", store.getUserString("stats maximized", "Windows"));
        assertEquals("0.111", store.getUserString("stats maximized x", "Windows"));
    }

    // d. toggleMaximized twice (windowmanagerimp.cpp:1959 flip):
    // false -> true persists "true", activeRect swaps to maximized;
    // true -> false persists "false", activeRect back to regular.
    @Test
    void toggleMaximizedTwiceFlipsFlagAndActiveRect() {
        SettingsStore store = newStore();
        WindowSettings first = WindowRectSettings.load(store, Window.STATS);
        assertFalse(first.isMaximized());
        WindowSettings second = WindowRectSettings.toggleMaximized(store, Window.STATS, first);
        assertTrue(second.isMaximized());
        assertEquals("true", store.getUserString("stats maximized", "Windows"));
        assertEquals(second.maximized(), WindowRectSettings.activeRect(second));
        assertEquals(new WindowRect(0.255f, 0.275f, 0.4275f, 0.45f),
                WindowRectSettings.activeRect(second));
        WindowSettings third = WindowRectSettings.toggleMaximized(store, Window.STATS, second);
        assertFalse(third.isMaximized());
        assertEquals("false", store.getUserString("stats maximized", "Windows"));
        assertEquals(third.regular(), WindowRectSettings.activeRect(third));
        // Null store still flips the returned copy (no persist).
        assertTrue(WindowRectSettings.toggleMaximized(null, Window.STATS, first).isMaximized());
    }

    // e. activeRect with maximized=true returns the maximized rect
    // (windowmanagerimp.cpp:1928 ternary); false returns regular.
    @Test
    void activeRectPicksByFlag() {
        WindowRect regular = new WindowRect(0.1f, 0.2f, 0.3f, 0.4f);
        WindowRect maximized = new WindowRect(0.5f, 0.6f, 0.7f, 0.8f);
        assertEquals(maximized,
                WindowRectSettings.activeRect(new WindowSettings(regular, maximized, true)));
        assertEquals(regular,
                WindowRectSettings.activeRect(new WindowSettings(regular, maximized, false)));
    }

    // f. saveUser/load round-trip incl. spaced key
    // "inventory container maximized x" (windows.hpp:68): regular
    // via saveRegular, maximized x 0.33 + flag true survive reload.
    @Test
    void saveUserLoadRoundTripSpacedKey() throws IOException {
        SettingsStore store = newStore();
        WindowRect regular = new WindowRect(0.11f, 0.22f, 0.33f, 0.44f);
        WindowRectSettings.saveRegular(store, Window.INVENTORY_CONTAINER, regular);
        store.setFloat("inventory container maximized x", "Windows", 0.33f);
        store.setBool("inventory container maximized", "Windows", true);
        Path file = tempDir.resolve("settings.cfg");
        store.saveUser(file);

        SettingsStore reloaded = newStore();
        reloaded.load(file);
        WindowSettings loaded = WindowRectSettings.load(reloaded, Window.INVENTORY_CONTAINER);
        assertEquals(regular, loaded.regular());
        assertEquals(0.33f, loaded.maximized().x());
        assertTrue(loaded.isMaximized());
    }

    // g. Pin/hidden (windows.hpp:28-29): cfg defaults false, savePin(true)
    // round-trips; COMPANION has no pin/hidden keys upstream, so every
    // pin/hidden call throws IllegalArgumentException and writes nothing.
    @Test
    void pinHiddenDefaultsRoundTripAndRejectNonPinnable() {
        SettingsStore store = newStore();
        assertFalse(WindowRectSettings.loadPin(store, Window.STATS));
        assertFalse(WindowRectSettings.loadHidden(store, Window.STATS));
        WindowRectSettings.savePin(store, Window.STATS, true);
        WindowRectSettings.saveHidden(store, Window.STATS, true);
        assertTrue(WindowRectSettings.loadPin(store, Window.STATS));
        assertTrue(WindowRectSettings.loadHidden(store, Window.STATS));
        assertEquals("true", store.getUserString("stats pin", "Windows"));
        assertEquals("true", store.getUserString("stats hidden", "Windows"));

        assertThrows(IllegalArgumentException.class,
                () -> WindowRectSettings.savePin(store, Window.COMPANION, true));
        assertThrows(IllegalArgumentException.class,
                () -> WindowRectSettings.saveHidden(store, Window.COMPANION, true));
        assertThrows(IllegalArgumentException.class,
                () -> WindowRectSettings.loadPin(store, Window.COMPANION));
        assertThrows(IllegalArgumentException.class,
                () -> WindowRectSettings.loadHidden(store, Window.COMPANION));
        assertNull(store.getUserString("companion pin", "Windows"));
        assertNull(store.getUserString("companion hidden", "Windows"));
    }

    // h. Delegation sanity (UiScale.fractionRect ==
    // windowmanagerimp.cpp:1931-1934 int-trunc + clamp): stats defaults
    // at 800x600 give w=(int)(0.4275*800)=342, left=(int)(0.015*800)=12.
    @Test
    void fractionRectUsesStatsDefaults() {
        WindowRect regular = WindowRectSettings.load(newStore(), Window.STATS).regular();
        float[] px = UiScale.fractionRect(regular.x(), regular.y(), regular.w(), regular.h(), 800, 600);
        assertEquals(342f, px[2]);
        assertEquals(12f, px[0]);
    }
}
