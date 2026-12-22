package io.github.jvmmw.settings;

import io.github.jvmmw.esm.GlobalMapImage;
import io.github.jvmmw.render.MapRaster;

/**
 * Map category values (components/settings/categories/map.hpp
 * @ f4bec41; defaults from files/settings-default.cfg:164-184).
 * A null store reads the catalog defaults, matching a fresh
 * OpenMW profile.
 */
public record MapSettings(int globalMapCellSize, boolean localMapHudFogOfWar, int localMapResolution,
                          int localMapWidgetSize, boolean global, boolean allowZooming,
                          int maxLocalViewingDistance) {
    public static MapSettings defaults() {
        return new MapSettings(GlobalMapImage.CELL_SIZE, false, MapRaster.RESOLUTION, 512, false, false, 10);
    }

    public static MapSettings read(SettingsStore store) {
        if (store == null) {
            return defaults();
        }
        try {
            return readOrThrow(store);
        } catch (IllegalStateException missing) {
            // Partial stores (headless probes) without the Map keys.
            return defaults();
        }
    }

    private static MapSettings readOrThrow(SettingsStore store) {
        MapSettings d = defaults();
        int cellSize = clamp(store.getInt("global map cell size", "Map"), 1, 50, d.globalMapCellSize());
        int resolution = Math.max(1, store.getInt("local map resolution", "Map"));
        int widgetSize = Math.max(1, store.getInt("local map widget size", "Map"));
        int maxViewing = Math.max(1, store.getInt("max local viewing distance", "Map"));
        return new MapSettings(cellSize,
            store.getBool("local map hud fog of war", "Map"),
            resolution,
            widgetSize,
            store.getBool("global", "Map"),
            store.getBool("allow zooming", "Map"),
            maxViewing);
    }

    private static int clamp(int value, int lo, int hi, int fallback) {
        if (value == 0) {
            return fallback;
        }
        return Math.max(lo, Math.min(hi, value));
    }
}
