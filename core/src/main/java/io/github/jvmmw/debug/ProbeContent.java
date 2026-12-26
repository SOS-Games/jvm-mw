package io.github.jvmmw.debug;

import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmReader;
import io.github.jvmmw.resource.TestData;

import java.util.List;

/**
 * Merged-content seam for the headless debug probes. When the viewer
 * binds its merged load ({@code EsmFile.loadAllPaths} over every enabled
 * content file, later files winning and DELE erasing), {@link #interior},
 * {@link #exterior}, {@link #interiors} and {@link #file} read that
 * merged view instead of reloading the single base file, so probe dumps
 * show the same plugin overrides and deletes the game plays. Unbound,
 * every helper falls open to the pre-merge behavior: one direct load of
 * {@code TestData.esmPath()}. Mirrors the other debug-probe holders
 * (bound by the app, empty headless).
 */
public final class ProbeContent {
    private static volatile EsmFile merged;

    private ProbeContent() {
    }

    /** Bind the app's already-merged content; {@code null} clears. */
    public static void bind(EsmFile content) {
        merged = content;
    }

    public static void clear() {
        merged = null;
    }

    /** The bound merged content, or {@code null} when unbound. */
    public static EsmFile merged() {
        return merged;
    }

    /** Bound merged file, or a single-file load of the base ESM. */
    public static EsmFile file() throws Exception {
        EsmFile bound = merged;
        if (bound != null) {
            return bound;
        }
        return EsmFile.load(EsmReader.open(TestData.esmPath()));
    }

    /** Merged interior winner, or the single-file interior load. */
    public static EsmFile.LoadedCell interior(String... wanted) throws Exception {
        EsmFile bound = merged;
        if (bound != null) {
            synchronized (bound) {
                return bound.loadInterior(wanted);
            }
        }
        return EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), wanted);
    }

    /** Merged exterior grid around one cell, or the single-file load. */
    public static EsmFile.LoadedCell exterior(int gridX, int gridY) throws Exception {
        EsmFile bound = merged;
        if (bound != null) {
            synchronized (bound) {
                return bound.loadExterior(gridX, gridY);
            }
        }
        return EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gridX, gridY);
    }

    /** Merged interior listing, or the single-file listing. */
    public static List<EsmFile.InteriorSummary> interiors() throws Exception {
        EsmFile bound = merged;
        if (bound != null) {
            synchronized (bound) {
                return bound.listInteriors();
            }
        }
        return EsmFile.listInteriors(EsmReader.open(TestData.esmPath()));
    }
}
