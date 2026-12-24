package io.github.jvmmw.debug;

/**
 * Live groundcover counts for the {@code groundcover.stats} console
 * command. The viewer binds one reused snapshot, mutated per
 * scene-count fill (beside FrameProfiler scene counts); headless
 * runs stay unbound. Mirrors the RenderProbe/TextureProbe holder
 * pattern.
 */
public final class GroundcoverProbe {
    /** instances/chunks loaded for the current exterior; draws/tris last finished frame. Mutable on purpose: the viewer reuses one instance instead of allocating per frame. */
    public static final class Snapshot {
        public int instances;
        public int chunks;
        public int draws;
        public int tris;

        public Snapshot(int instances, int chunks, int draws, int tris) {
            this.instances = instances;
            this.chunks = chunks;
            this.draws = draws;
            this.tris = tris;
        }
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
