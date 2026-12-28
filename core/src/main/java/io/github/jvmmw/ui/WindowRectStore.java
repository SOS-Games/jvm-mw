package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.core.WindowRect;
import io.github.sosgames.engine.ui.RectStore;

import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.settings.WindowRectSettings;

/**
 * RectStore adapter over WindowRectSettings, bound to one
 * tracked window at construction. The screen name passed by
 * the engine WindowChrome is ignored here: the window
 * binding already says where the rect lives. A null settings
 * store loads nothing and saves nothing, matching the old
 * defaults-only drag path.
 */
public final class WindowRectStore implements RectStore {

    // Journal keys (see forJournal): the [Windows] category and the
    // "<prefix> x|y|w|h" naming of WindowRectSettings (categories/
    // windows.hpp @ f4bec41), with a prefix upstream never defines.
    private static final String JOURNAL_CATEGORY = "Windows";
    private static final String JOURNAL_PREFIX = "journal";

    private final SettingsStore store;
    private final WindowRectSettings.Window window;
    private final boolean journal;

    public WindowRectStore(SettingsStore store, WindowRectSettings.Window window) {
        this.store = store;
        this.window = window;
        this.journal = false;
    }

    private WindowRectStore(SettingsStore store, boolean journal) {
        this.store = store;
        this.window = null;
        this.journal = journal;
    }

    /**
     * Journal adapter over the "journal x|y|w|h" [Windows] keys.
     * Upstream has no journal tracked window: mwgui/settings.cpp
     * @ f4bec41 defines 16 WindowSettingValues factories (none for
     * the journal) and files/settings-default.cfg has no [Windows]
     * journal rect, so there is no transcribed default to fall
     * back to. Absent keys therefore load null here (the caller
     * keeps today's packed, centered placement) instead of the
     * sibling adapters' default rect. Saves mirror
     * WindowRectSettings.saveRegular (regular fractions plus the
     * maximized flag cleared); the journal has no maximized rect
     * or gesture, so only the flag write carries over.
     */
    public static WindowRectStore forJournal(SettingsStore store) {
        return new WindowRectStore(store, true);
    }

    @Override
    public WindowRect load(String screenName) {
        if (store == null) {
            return null;
        }
        if (journal) {
            String x = store.getUserString(JOURNAL_PREFIX + " x", JOURNAL_CATEGORY);
            String y = store.getUserString(JOURNAL_PREFIX + " y", JOURNAL_CATEGORY);
            String w = store.getUserString(JOURNAL_PREFIX + " w", JOURNAL_CATEGORY);
            String h = store.getUserString(JOURNAL_PREFIX + " h", JOURNAL_CATEGORY);
            if (x == null || y == null || w == null || h == null) {
                return null;
            }
            return new WindowRect(Float.parseFloat(x), Float.parseFloat(y),
                    Float.parseFloat(w), Float.parseFloat(h));
        }
        WindowRectSettings.WindowRect rect =
                WindowRectSettings.activeRect(WindowRectSettings.load(store, window));
        return new WindowRect(rect.x(), rect.y(), rect.w(), rect.h());
    }

    @Override
    public void save(String screenName, WindowRect rect) {
        if (store == null) {
            return;
        }
        if (journal) {
            store.setFloat(JOURNAL_PREFIX + " x", JOURNAL_CATEGORY, rect.x());
            store.setFloat(JOURNAL_PREFIX + " y", JOURNAL_CATEGORY, rect.y());
            store.setFloat(JOURNAL_PREFIX + " w", JOURNAL_CATEGORY, rect.w());
            store.setFloat(JOURNAL_PREFIX + " h", JOURNAL_CATEGORY, rect.h());
            store.setBool(JOURNAL_PREFIX + " maximized", JOURNAL_CATEGORY, false);
            return;
        }
        WindowRectSettings.saveRegular(store, window,
                new WindowRectSettings.WindowRect(rect.x(), rect.y(), rect.w(), rect.h()));
    }
}
