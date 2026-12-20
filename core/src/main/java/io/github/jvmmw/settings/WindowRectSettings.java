package io.github.jvmmw.settings;

import java.util.Objects;

/**
 * Tracked-window rectangle/visibility persistence as a pure model
 * over {@link SettingsStore}, ported from OpenMW @ f4bec41.
 *
 * <p>Upstream keeps live {@code SettingValue} references
 * ({@code mwgui/settings.hpp:8-21}: {@code WindowRectSettingValues}
 * of mX/mY/mW/mH refs plus {@code mIsMaximized}) built by the 16
 * {@code make*WindowSettingValues} factories
 * ({@code mwgui/settings.cpp:7-309}); reads fall back user ->
 * defaults.bin and never throw when the key exists upstream
 * ({@code components/settings/settings.cpp:201-214}). Java has no
 * defaults.bin layer for {@code [Windows]} and
 * {@link SettingsStore#getFloat} throws when a key is absent, so
 * this model reads {@link SettingsStore#getUserString} (null when
 * unset) and falls back to the {@code settings-default.cfg}
 * {@code [Windows]} values transcribed on each {@link Window}
 * constant (cfg :692+ @ f4bec41). Zero catalog edits: cataloguing
 * {@code [Windows]} would break the 21-entry invariant asserted by
 * {@code SettingsStoreTest}. Values are copies, not live refs:
 * writes go through the explicit save methods below instead of
 * {@code SettingValue::set} write-through.
 *
 * <p>Null store = defaults-only mode: loads return the transcribed
 * defaults and writes are no-ops ({@link #toggleMaximized} still
 * returns the flipped copy). The controller-menus guard in
 * {@code onWindowChangeCoord} (windowmanagerimp.cpp:1966-1969)
 * has no Java analog and is excluded.
 */
public final class WindowRectSettings {
    // OpenMW categories/windows.hpp:20 @ f4bec41: category "Windows".
    private static final String CATEGORY = "Windows";

    private WindowRectSettings() {
    }

    // OpenMW mwgui/settings.hpp:8-14 @ f4bec41 (WindowRectSettingValues:
    // mX/mY/mW/mH float refs; here value fractions of the view size).
    public record WindowRect(float x, float y, float w, float h) {
    }

    // OpenMW categories/windows.hpp:20-171 @ f4bec41 (keys "<prefix> x|y|w|h",
    // "<prefix> maximized x|y|w|h", "<prefix> maximized"; pin/hidden only
    // stats :28-29, spells :39-40, map :50-51, inventory :61-62) and
    // mwgui/settings.cpp:7-309 @ f4bec41 (16 factories, uniform copy).
    // Rect defaults transcribed from files/settings-default.cfg [Windows]
    // :692-879 @ f4bec41; maximized flag and pin/hidden default false.
    public enum Window {
        ALCHEMY("alchemy", false,
                new WindowRect(0.25f, 0.25f, 0.5f, 0.5f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        BARTER("barter", false,
                new WindowRect(0.6f, 0.27f, 0.38f, 0.63f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        COMPANION("companion", false,
                new WindowRect(0.6f, 0.27f, 0.38f, 0.63f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        CONSOLE("console", false,
                new WindowRect(0.255f, 0.215f, 0.49f, 0.3125f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        CONTAINER("container", false,
                new WindowRect(0.49f, 0.54f, 0.39f, 0.38f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        DEBUG("debug", false,
                new WindowRect(0.7f, 0.0f, 0.3f, 1.0f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        DIALOGUE("dialogue", false,
                new WindowRect(0.15f, 0.5f, 0.7f, 0.45f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        INVENTORY("inventory", true,
                new WindowRect(0.015f, 0.54f, 0.45f, 0.38f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        INVENTORY_BARTER("inventory barter", false,
                new WindowRect(0.015f, 0.54f, 0.45f, 0.38f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        INVENTORY_COMPANION("inventory companion", false,
                new WindowRect(0.015f, 0.54f, 0.45f, 0.38f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        INVENTORY_CONTAINER("inventory container", false,
                new WindowRect(0.015f, 0.54f, 0.45f, 0.38f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        MAP("map", true,
                new WindowRect(0.63f, 0.015f, 0.36f, 0.37f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        POSTPROCESSOR("postprocessor", false,
                new WindowRect(0.01f, 0.02f, 0.44f, 0.95f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        SETTINGS("settings", false,
                new WindowRect(0.1f, 0.1f, 0.8f, 0.8f),
                new WindowRect(0.015f, 0.02f, 0.97f, 0.875f)),
        SPELLS("spells", true,
                new WindowRect(0.63f, 0.39f, 0.36f, 0.51f),
                new WindowRect(0.32f, 0.02f, 0.36f, 0.88f)),
        STATS("stats", true,
                new WindowRect(0.015f, 0.015f, 0.4275f, 0.45f),
                new WindowRect(0.255f, 0.275f, 0.4275f, 0.45f));

        private final String keyPrefix;
        private final boolean pinnable;
        private final WindowRect defaultRegular;
        private final WindowRect defaultMaximized;

        Window(String keyPrefix, boolean pinnable,
               WindowRect defaultRegular, WindowRect defaultMaximized) {
            this.keyPrefix = keyPrefix;
            this.pinnable = pinnable;
            this.defaultRegular = defaultRegular;
            this.defaultMaximized = defaultMaximized;
        }

        public String keyPrefix() {
            return keyPrefix;
        }

        public boolean pinnable() {
            return pinnable;
        }
    }

    // OpenMW mwgui/settings.hpp:16-21 @ f4bec41 (WindowSettingValues:
    // mRegular, mMaximized, mIsMaximized). The flag component is named
    // isMaximized (upstream mIsMaximized) because a record cannot carry
    // two components named maximized.
    public record WindowSettings(WindowRect regular, WindowRect maximized, boolean isMaximized) {
    }

    // OpenMW mwgui/settings.cpp:7-309 @ f4bec41 (16 make* factories: regular
    // x/y/w/h, maximized x/y/w/h, maximized flag, in that order). Per key:
    // user string parsed as float/bool, else the transcribed cfg default.
    // Null store returns all defaults; a malformed user number throws
    // NumberFormatException from Float.parseFloat, as upstream getFloat.
    public static WindowSettings load(SettingsStore store, Window win) {
        Objects.requireNonNull(win, "win");
        String prefix = win.keyPrefix();
        WindowRect regular = new WindowRect(
                floatValue(store, prefix + " x", win.defaultRegular.x()),
                floatValue(store, prefix + " y", win.defaultRegular.y()),
                floatValue(store, prefix + " w", win.defaultRegular.w()),
                floatValue(store, prefix + " h", win.defaultRegular.h()));
        WindowRect maximized = new WindowRect(
                floatValue(store, prefix + " maximized x", win.defaultMaximized.x()),
                floatValue(store, prefix + " maximized y", win.defaultMaximized.y()),
                floatValue(store, prefix + " maximized w", win.defaultMaximized.w()),
                floatValue(store, prefix + " maximized h", win.defaultMaximized.h()));
        boolean isMaximized = boolValue(store, prefix + " maximized", false);
        return new WindowSettings(regular, maximized, isMaximized);
    }

    // OpenMW windowmanagerimp.cpp:1924-1940 @ f4bec41 (trackWindow rect pick
    // at :1928: mIsMaximized ? mMaximized : mRegular).
    public static WindowRect activeRect(WindowSettings s) {
        Objects.requireNonNull(s, "s");
        return s.isMaximized() ? s.maximized() : s.regular();
    }

    // OpenMW windowmanagerimp.cpp:1980-1985 @ f4bec41 (onWindowChangeCoord:
    // write regular fractions, then mIsMaximized.set(false); maximized rect
    // untouched). Controller-menus guard :1966-1969 excluded (no Java analog).
    public static void saveRegular(SettingsStore store, Window win, WindowRect r) {
        Objects.requireNonNull(win, "win");
        Objects.requireNonNull(r, "r");
        if (store == null) {
            return;
        }
        String prefix = win.keyPrefix();
        store.setFloat(prefix + " x", CATEGORY, r.x());
        store.setFloat(prefix + " y", CATEGORY, r.y());
        store.setFloat(prefix + " w", CATEGORY, r.w());
        store.setFloat(prefix + " h", CATEGORY, r.h());
        store.setBool(prefix + " maximized", CATEGORY, false);
    }

    // OpenMW windowmanagerimp.cpp:1942-1960 @ f4bec41 (toggleMaximized flag
    // flip at :1959: mIsMaximized.set(!mIsMaximized.get())). Upstream flips
    // the live SettingValue; here the supplied copy is flipped and persisted.
    public static WindowSettings toggleMaximized(SettingsStore store, Window win, WindowSettings s) {
        Objects.requireNonNull(win, "win");
        Objects.requireNonNull(s, "s");
        boolean flipped = !s.isMaximized();
        if (store != null) {
            store.setBool(win.keyPrefix() + " maximized", CATEGORY, flipped);
        }
        return new WindowSettings(s.regular(), s.maximized(), flipped);
    }

    // OpenMW categories/windows.hpp:28-29 @ f4bec41 (stats pin; same shape
    // spells :39-40, map :50-51, inventory :61-62; no key for other windows).
    public static boolean loadPin(SettingsStore store, Window win) {
        Objects.requireNonNull(win, "win");
        requirePinnable(win);
        return boolValue(store, win.keyPrefix() + " pin", false);
    }

    // OpenMW categories/windows.hpp:29 @ f4bec41 (stats hidden; same shape
    // spells :40, map :51, inventory :62; no key for other windows).
    public static boolean loadHidden(SettingsStore store, Window win) {
        Objects.requireNonNull(win, "win");
        requirePinnable(win);
        return boolValue(store, win.keyPrefix() + " hidden", false);
    }

    // OpenMW categories/windows.hpp:28 @ f4bec41 (stats pin key).
    public static void savePin(SettingsStore store, Window win, boolean value) {
        Objects.requireNonNull(win, "win");
        requirePinnable(win);
        if (store == null) {
            return;
        }
        store.setBool(win.keyPrefix() + " pin", CATEGORY, value);
    }

    // OpenMW categories/windows.hpp:29 @ f4bec41 (stats hidden key).
    public static void saveHidden(SettingsStore store, Window win, boolean value) {
        Objects.requireNonNull(win, "win");
        requirePinnable(win);
        if (store == null) {
            return;
        }
        store.setBool(win.keyPrefix() + " hidden", CATEGORY, value);
    }

    // Java guard only: pin/hidden keys exist upstream solely for the four
    // pinnable windows (categories/windows.hpp:28-29,39-40,50-51,61-62).
    private static void requirePinnable(Window win) {
        if (!win.pinnable()) {
            throw new IllegalArgumentException("window has no pin setting: " + win.keyPrefix());
        }
    }

    // OpenMW settings.cpp:232-235 @ f4bec41 (getFloat via parseNumberFromSetting)
    // with the user-string fallback replacing the throwing absent-key read.
    private static float floatValue(SettingsStore store, String name, float defaultValue) {
        if (store == null) {
            return defaultValue;
        }
        String value = store.getUserString(name, CATEGORY);
        return value == null ? defaultValue : Float.parseFloat(value);
    }

    // OpenMW settings.cpp:272-276 @ f4bec41 (getBool: ciEqual(value, "true"))
    // with the user-string fallback replacing the throwing absent-key read.
    private static boolean boolValue(SettingsStore store, String name, boolean defaultValue) {
        if (store == null) {
            return defaultValue;
        }
        String value = store.getUserString(name, CATEGORY);
        return value == null ? defaultValue : "true".equalsIgnoreCase(value);
    }
}
