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

    private final SettingsStore store;
    private final WindowRectSettings.Window window;

    public WindowRectStore(SettingsStore store, WindowRectSettings.Window window) {
        this.store = store;
        this.window = window;
    }

    @Override
    public WindowRect load(String screenName) {
        if (store == null) {
            return null;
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
        WindowRectSettings.saveRegular(store, window,
                new WindowRectSettings.WindowRect(rect.x(), rect.y(), rect.w(), rect.h()));
    }
}
