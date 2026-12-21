package io.github.jvmmw.debug;

/**
 * Live groundcover counts for the {@code groundcover.stats} console
 * command. The viewer binds a fresh snapshot per frame (beside
 * FrameProfiler scene counts); headless runs stay unbound. Mirrors the
 * RenderProbe/TextureProbe holder pattern.
 */
public final class GroundcoverProbe {
    /** instances/chunks loaded for the current exterior; draws/tris last finished frame. */
    public record Snapshot(int instances, int chunks, int draws, int tris) {
    }

    private static volatile Snapshot bound;

    private GroundcoverProbe() {
    }

    public static void bind(Snapshot snapshot) {
        bound = snapshot;
    }

    public static void clear() {
        bound = null;
    }

    public static Snapshot snapshot() {
        return bound;
    }
}
