package io.github.jvmmw.debug;

import java.util.function.Supplier;

/**
 * Live map-exploration readout for the engine console
 * (map.info). Bound by JvmMwApp once the game runs; unbound
 * headless, where the command only reports zeroes.
 */
public final class MapProbe {

    public record Snapshot(int exploredCells, int visitedNamed, int exteriorFogCells,
                           int interiorFogCells, int interiorFogSegments, int customMarkers,
                           boolean globalBuilt, int overlayVersion) {
    }

    private static volatile Supplier<Snapshot> supplier;

    private MapProbe() {
    }

    public static void bind(Supplier<Snapshot> supplier) {
        MapProbe.supplier = supplier;
    }

    public static Snapshot snapshot() {
        Supplier<Snapshot> current = supplier;
        return current == null ? null : current.get();
    }
}
