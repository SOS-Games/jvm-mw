package io.github.jvmmw.debug;

/**
 * Live crime state for the {@code crime} console command. The
 * viewer binds a fresh snapshot per frame (beside the other probe
 * binds); headless runs stay unbound. Mirrors the
 * GroundcoverProbe holder pattern.
 */
public final class CrimeProbe {
    /** Player bounty, crime-id counters, and witness memory size. */
    public record Snapshot(int bounty, int currentCrimeId, int paidCrimeId,
                           int witnesses, int stolenItems) {
    }

    private static volatile Snapshot bound;

    private CrimeProbe() {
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
